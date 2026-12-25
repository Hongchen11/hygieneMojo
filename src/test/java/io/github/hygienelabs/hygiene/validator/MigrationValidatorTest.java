package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.TestGit;
import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.HygieneConfiguration;
import io.github.hygienelabs.hygiene.model.Severity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static io.github.hygienelabs.hygiene.TestProjects.link;
import static io.github.hygienelabs.hygiene.TestProjects.write;
import static org.assertj.core.api.Assertions.assertThat;

class MigrationValidatorTest {

    private static final String DIR = "src/main/resources/db/migration/";

    @TempDir
    Path root;

    private final HygieneConfiguration cfg = new HygieneConfiguration();

    @BeforeEach
    void branch() throws Exception {
        cfg.setCheckMigrations(true);
        TestGit.init(root);
        write(root, DIR + "V1__init.sql", "create table a (id int);\n");
        write(root, DIR + "V3__more.sql", "create table b (id int);\n");
        write(root, DIR + "R__view.sql", "select 1;\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "-c", "feature");
    }

    private List<Finding> run() {
        return new MigrationValidator().validate(context(root, cfg));
    }

    @Test
    void doesNothingUnlessEnabled() throws Exception {
        write(root, DIR + "V1__init.sql", "changed\n");
        cfg.setCheckMigrations(false);

        assertThat(run()).isEmpty();
    }

    @Test
    void newMigrationsAndRepeatableOnesPass() throws Exception {
        write(root, DIR + "V4__next.sql", "x\n");
        write(root, DIR + "V4__next.sql", "edited before it was merged\n");
        write(root, DIR + "R__view.sql", "select 2;\n");
        write(root, DIR + "U3__undo.sql", "x\n");
        TestGit.commitAll(root);

        assertThat(run()).isEmpty();
    }

    @Test
    void editedMigrationIsError() throws Exception {
        write(root, DIR + "V1__init.sql", "create table a (id bigint);\n");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.ruleId()).isEqualTo("HM-DB-001");
            assertThat(f.message()).contains("already on main was edited", "V1__init.sql");
            assertThat(f.location().filePath()).isEqualTo(DIR + "V1__init.sql");
        });
    }

    @Test
    void renamedMigrationIsError() throws Exception {
        Files.move(root.resolve(DIR + "V3__more.sql"), root.resolve(DIR + "V4__more.sql"));
        TestGit.commitAll(root);

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-001");
            assertThat(f.message()).contains("deleted or renamed", "V3__more.sql");
            assertThat(f.location()).isNull();
        });
    }

    @Test
    void linkedMigrationIsNotReportedAsDeleted() throws Exception {
        TestGit.git(root, "switch", "-q", "main");
        write(root, "shared/users.sql", "x\n");
        link(root.resolve(DIR + "V4__users.sql"), root.resolve("shared/users.sql"));
        TestGit.commitAll(root);

        assertThat(run()).isEmpty();
    }

    @Test
    void sameVersionInOneDirectoryIsError() throws Exception {
        write(root, DIR + "V4__a.sql", "x\n");
        write(root, DIR + "V4_0__b.sql", "x\n");
        write(root, DIR + "h2/V4__a.sql", "x\n");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-002");
            assertThat(f.message()).contains("V4__a.sql", "V4_0__b.sql");
        });
    }

    @Test
    void sameVersionInTwoSubfoldersIsError() throws Exception {
        write(root, DIR + "2024/V7__customers.sql", "x\n");
        write(root, DIR + "2025/V7__orders.sql", "x\n");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-002");
            assertThat(f.message()).contains("V7__customers.sql", "V7__orders.sql", "src/main/resources/db/migration:");
        });
    }

    @Test
    void vendorFoldersAndModulesKeepTheirOwnVersions() throws Exception {
        write(root, DIR + "h2/V7__a.sql", "x\n");
        write(root, DIR + "postgresql/2024/V7__a.sql", "x\n");
        write(root, "orders/src/main/resources/db/migration/V7__a.sql", "x\n");
        assertThat(run()).isEmpty();

        write(root, DIR + "postgresql/2025/V7__b.sql", "x\n");
        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-002");
            assertThat(f.message()).contains("db/migration/postgresql:", "V7__a.sql", "V7__b.sql");
        });
    }

    @Test
    void postgresAndMssqlFoldersKeepTheirOwnVersions() throws Exception {
        write(root, DIR + "postgres/V7__a.sql", "x\n");
        write(root, DIR + "mssql/V7__a.sql", "x\n");
        write(root, DIR + "MSSQL/2024/V8__a.sql", "x\n");
        write(root, DIR + "postgres/2024/V8__a.sql", "x\n");

        assertThat(run()).isEmpty();
    }

    @Test
    void foldersThatShareAVersionOnTheBranchKeepTheirOwnVersions() throws Exception {
        TestGit.git(root, "switch", "-q", "main");
        write(root, DIR + "master/V1__init.sql", "x\n");
        write(root, DIR + "tenant/V1__init.sql", "x\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "feature");
        TestGit.git(root, "merge", "-q", "main");
        write(root, DIR + "master/V5__users.sql", "x\n");
        write(root, DIR + "tenant/V5__orders.sql", "x\n");
        assertThat(run()).isEmpty();

        write(root, DIR + "tenant/2025/V5__more.sql", "x\n");
        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-002");
            assertThat(f.message()).contains("db/migration/tenant:", "V5__orders.sql", "2025/V5__more.sql");
        });
    }

    @Test
    void foldersAreNotComparedWithEachOtherWithoutTheBranch() throws Exception {
        write(root, DIR + "master/V7__init.sql", "x\n");
        write(root, DIR + "tenant/V7__init.sql", "x\n");
        TestGit.git(root, "branch", "-D", "main");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.INFO);
            assertThat(f.message()).contains("could not compare with 'main'");
        });

        write(root, DIR + "tenant/V7__more.sql", "x\n");
        assertThat(run()).filteredOn(f -> f.severity() == Severity.ERROR).singleElement()
                .satisfies(f -> assertThat(f.message()).contains("db/migration/tenant: V7__init.sql, V7__more.sql"));
    }

    @Test
    void duplicateMessageNamesTheSubfolders() throws Exception {
        write(root, DIR + "2024/V9__init.sql", "x\n");
        write(root, DIR + "2025/V9__init.sql", "x\n");

        assertThat(run()).singleElement().satisfies(f ->
                assertThat(f.message()).contains("2024/V9__init.sql, 2025/V9__init.sql"));
    }

    @Test
    void versionThatTheBranchGotInAnotherSubfolderIsError() throws Exception {
        write(root, DIR + "2025/V4__mine.sql", "x\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "main");
        write(root, DIR + "2024/V4__theirs.sql", "x\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "feature");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-002");
            assertThat(f.message()).contains("V4__mine.sql has the same version", "V4__theirs.sql on main");
        });
    }

    @Test
    void lowerVersionInASubfolderIsWarning() throws Exception {
        write(root, DIR + "2025/V2__late.sql", "x\n");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-003");
            assertThat(f.message()).contains("V2__late.sql has a lower version", "V3__more.sql");
        });
    }

    @Test
    void versionThatTheBranchGotInTheMeantimeIsError() throws Exception {
        write(root, DIR + "V4__mine.sql", "x\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "main");
        write(root, DIR + "V4__theirs.sql", "x\n");
        TestGit.commitAll(root);
        TestGit.git(root, "switch", "-q", "feature");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo("HM-DB-002");
            assertThat(f.message()).contains("V4__mine.sql has the same version", "V4__theirs.sql on main");
        });
    }

    @Test
    void lowerVersionThanOnTheBranchIsWarning() throws Exception {
        write(root, DIR + "V2.5__late.sql", "x\n");

        assertThat(run()).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-DB-003");
            assertThat(f.message()).contains("V2.5__late.sql has a lower version", "V3__more.sql");
        });
    }

    @Test
    void otherDirectoriesCountOnlyWhenConfigured() throws Exception {
        write(root, "sql/V1__a.sql", "x\n");
        write(root, "sql/V1__b.sql", "x\n");
        write(root, "src/test/resources/db/migration/V1__a.sql", "x\n");
        write(root, "src/test/resources/db/migration/V1__b.sql", "x\n");
        assertThat(run()).isEmpty();

        cfg.setMigrationPath("sql");
        assertThat(run()).extracting(Finding::ruleId).containsExactly("HM-DB-002");
    }

    @Test
    void duplicatesAreFoundWithoutABranchToCompareWith() throws Exception {
        write(root, DIR + "V3__again.sql", "x\n");
        cfg.setBaselineBranch("nope");

        assertThat(run()).extracting(Finding::severity).containsExactly(Severity.ERROR, Severity.INFO);
    }

    @Test
    void versionsCompareAsNumbers() {
        assertThat(version("V10__x.sql")).isGreaterThan(version("V9.9__x.sql"));
        assertThat(version("a/V1.0.0__x.sql")).isEqualTo(version("V001__y.sql"));
        assertThat(version("V20261223174500123__x.sql")).isGreaterThan(version("V2_1__x.sql"));
        assertThat(version("V1_x.sql")).isNull();
        assertThat(version("V1__x.sql.bak")).isNull();
    }

    private static MigrationValidator.Version version(String path) {
        return MigrationValidator.Version.of(path);
    }
}
