package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.FindingLocation;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// flyway migrations that git merges without a conflict, but that fail when they reach a database
public final class MigrationValidator implements HygieneValidator {

    static final String CHANGED = "HM-DB-001";
    static final String DUPLICATE = "HM-DB-002";
    static final String OUT_OF_ORDER = "HM-DB-003";

    // the names Spring Boot puts in place of {vendor} (DatabaseDriver ids), and the short names people often use
    // instead; a folder with one of them is a set of its own
    private static final Set<String> VENDORS = Set.of("clickhouse", "db2", "db2_as400", "derby", "firebird", "h2",
            "hana", "hsqldb", "informix", "jtds", "mariadb", "mssql", "mysql", "oracle", "postgres", "postgresql",
            "redshift", "sqlite", "sqlserver", "teradata", "testcontainers");
    // V1__init.sql, V2.1__x.sql, V2_1__x.sql. repeatable (R__) and undo (U1__) migrations may change
    private static final Pattern VERSIONED = Pattern.compile("V(\\d+(?:[._]\\d+)*)__.*\\.sql");

    record Version(List<BigInteger> parts) implements Comparable<Version> {

        // null when the file is not a versioned migration
        static Version of(String path) {
            Matcher matcher = VERSIONED.matcher(ValidatorFileUtils.fileName(path));
            if (!matcher.matches()) return null;
            List<BigInteger> parts = new ArrayList<>();
            for (String part : matcher.group(1).split("[._]")) parts.add(new BigInteger(part));
            // for flyway 1.0 and 1 are the same version
            while (parts.size() > 1 && parts.get(parts.size() - 1).signum() == 0) parts.remove(parts.size() - 1);
            return new Version(List.copyOf(parts));
        }

        @Override
        public int compareTo(Version other) {
            for (int i = 0; i < Math.max(parts.size(), other.parts.size()); i++) {
                int result = part(i).compareTo(other.part(i));
                if (result != 0) return result;
            }
            return 0;
        }

        private BigInteger part(int i) {
            return i < parts.size() ? parts.get(i) : BigInteger.ZERO;
        }
    }

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        HygieneConfiguration cfg = context.getConfiguration();
        if (!cfg.isCheckMigrations()) return List.of();

        Set<String> current = migrations(RepositoryFiles.list(context), cfg);
        List<Finding> compared = new ArrayList<>();
        Set<String> separate = null;
        try {
            separate = compare(context.getProjectRoot(), current, cfg, compared);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            compared.add(notCompared(cfg.getBaselineBranch()));
        } catch (IOException e) {
            compared.add(notCompared(cfg.getBaselineBranch()));
        }
        List<Finding> findings = new ArrayList<>();
        findDuplicates(current, cfg, separate, findings);
        findings.addAll(compared);
        return List.copyOf(findings);
    }

    private static Set<String> migrations(List<String> paths, HygieneConfiguration cfg) {
        Set<String> result = new TreeSet<>();
        for (String path : paths) {
            if (("/" + path).contains("/" + cfg.getMigrationPath() + "/")
                    && !RepositoryFiles.isTestSource(path) && Version.of(path) != null) {
                result.add(path);
            }
        }
        return result;
    }

    // per set: Flyway reads the subfolders too, but db/migration/h2 and db/migration/postgresql
    // have the same versions on purpose, and every module has its own db/migration
    private void findDuplicates(Set<String> current, HygieneConfiguration cfg, Set<String> separate,
                                List<Finding> findings) {
        Map<String, Map<Version, List<String>>> byDirectory = new LinkedHashMap<>();
        for (String path : current) {
            // without the branch nobody knows which folders belong together, and a guess must not fail the build
            String set = separate == null ? path.substring(0, path.lastIndexOf('/')) : migrationSet(path, cfg, separate);
            byDirectory.computeIfAbsent(set, d -> new TreeMap<>())
                    .computeIfAbsent(Version.of(path), v -> new ArrayList<>()).add(path);
        }
        byDirectory.forEach((directory, versions) -> versions.values().forEach(paths -> {
            if (paths.size() < 2) return;
            // with the subfolder, so that two files named V1__init.sql can be told apart
            String names = String.join(", ", paths.stream().map(p -> p.substring(directory.length() + 1)).toList());
            findings.add(finding(Severity.ERROR, DUPLICATE, paths.get(paths.size() - 1),
                    "Migrations with the same version in " + directory + ": " + names
                            + " — Flyway refuses to start. Give one of them a new version."));
        }));
    }

    // returns the folders that are sets of their own, see separateFolders. null when the branch can't be read
    private Set<String> compare(File root, Set<String> current, HygieneConfiguration cfg, List<Finding> findings)
            throws IOException, InterruptedException {
        String base = GitDiff.mergeBase(root, cfg.getBaselineBranch());
        String known = base == null ? null : Commands.gitOutput(root, "ls-tree", "-r", "--name-only", "-z", base);
        String modified = base == null ? null : Commands.gitOutput(root,
                "diff", "--name-only", "-z", "--no-renames", "--diff-filter=M", "--relative", base);
        if (known == null || modified == null) {
            findings.add(notCompared(cfg.getBaselineBranch()));
            return null;
        }

        Set<String> before = migrations(List.of(known.split("\0")), cfg);
        Set<String> changed = migrations(List.of(modified.split("\0")), cfg);
        for (String path : before) {
            if (!current.contains(path)) {
                findings.add(finding(Severity.ERROR, CHANGED, null, "Migration that is already on "
                        + cfg.getBaselineBranch() + " was deleted or renamed: " + path
                        + " — databases that ran it fail Flyway's validation. Restore it and add a new migration instead."));
            } else if (changed.contains(path)) {
                findings.add(finding(Severity.ERROR, CHANGED, path, "Migration that is already on "
                        + cfg.getBaselineBranch() + " was edited: " + path
                        + " — databases that ran it fail Flyway's checksum validation. Undo the edit and add a new migration instead."));
            }
        }

        // the branch may have moved on since this one was started, and git merges two new files without a conflict
        Set<String> onBranch = new TreeSet<>(before);
        for (String ref : List.of(cfg.getBaselineBranch(), "origin/" + cfg.getBaselineBranch())) {
            String tree = Commands.gitOutput(root, "ls-tree", "-r", "--name-only", "-z", ref);
            if (tree != null) onBranch.addAll(migrations(List.of(tree.split("\0")), cfg));
        }
        Set<String> separate = separateFolders(onBranch, cfg);
        for (String path : current) {
            if (!onBranch.contains(path)) checkNew(path, current, onBranch, cfg, separate, findings);
        }
        return separate;
    }

    // Folders such as master/ and tenant/ that already share a version on the branch: Flyway would not start
    // if it read them together, so they are run separately and each is a set of its own.
    static Set<String> separateFolders(Set<String> onBranch, HygieneConfiguration cfg) {
        Map<String, Map<Version, Set<String>>> folders = new LinkedHashMap<>();
        for (String path : onBranch) {
            String set = migrationSet(path, cfg);
            String rest = path.substring(set.length() + 1);
            int slash = rest.indexOf('/');
            String folder = slash < 0 ? "" : rest.substring(0, slash);
            folders.computeIfAbsent(set, s -> new TreeMap<>())
                    .computeIfAbsent(Version.of(path), v -> new TreeSet<>()).add(folder);
        }
        Set<String> result = new TreeSet<>();
        folders.forEach((set, versions) -> versions.values().forEach(names -> {
            if (names.size() < 2) return;
            for (String name : names) {
                if (!name.isEmpty()) result.add(set + "/" + name);
            }
        }));
        return result;
    }

    private void checkNew(String path, Set<String> current, Set<String> onBranch, HygieneConfiguration cfg,
                          Set<String> separate, List<Finding> findings) {
        String branch = cfg.getBaselineBranch();
        Version version = Version.of(path);
        String set = migrationSet(path, cfg, separate);
        String newer = null;
        for (String other : onBranch) {
            if (!migrationSet(other, cfg, separate).equals(set)) continue;
            int order = Version.of(other).compareTo(version);
            if (order == 0 && !current.contains(other)) {
                findings.add(finding(Severity.ERROR, DUPLICATE, path, "New migration " + path
                        + " has the same version as " + other + " on " + branch
                        + " — once both are merged, Flyway refuses to start. Give yours a new version."));
                return;
            }
            if (order > 0) newer = other;
        }
        if (newer != null) {
            findings.add(finding(Severity.WARNING, OUT_OF_ORDER, path, "New migration " + path
                    + " has a lower version than " + newer + " on " + branch
                    + " — unless outOfOrder is set, Flyway does not run it on databases that are ahead."));
        }
    }

    // the db/migration folder the file is in, with the vendor folder below it if there is one
    static String migrationSet(String path, HygieneConfiguration cfg) {
        String marker = "/" + cfg.getMigrationPath() + "/";
        int end = ("/" + path).indexOf(marker) + marker.length() - 1; // index in path just after the marker
        String folder = path.substring(0, end - 1);
        String rest = path.substring(end);
        int slash = rest.indexOf('/');
        if (slash > 0 && VENDORS.contains(rest.substring(0, slash).toLowerCase(Locale.ROOT))) {
            return folder + "/" + rest.substring(0, slash);
        }
        return folder;
    }

    // the same, and one more folder down when that folder is one of the separate ones
    static String migrationSet(String path, HygieneConfiguration cfg, Set<String> separate) {
        String set = migrationSet(path, cfg);
        String rest = path.substring(set.length() + 1);
        int slash = rest.indexOf('/');
        if (slash > 0 && separate.contains(set + "/" + rest.substring(0, slash))) {
            return set + "/" + rest.substring(0, slash);
        }
        return set;
    }

    private Finding finding(Severity severity, String ruleId, String path, String message) {
        return Finding.of(severity, getClass().getSimpleName(), message, ruleId,
                path == null ? null : FindingLocation.file(path));
    }

    private Finding notCompared(String branch) {
        return finding(Severity.INFO, CHANGED, null, "Migrations were not checked for edits: could not compare with '"
                + branch + "'. Is the branch fetched? CI checkouts are often shallow.");
    }
}
