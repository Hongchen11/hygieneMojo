package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.Severity;
import io.github.hygienelabs.hygiene.model.ValidationContext;
import org.apache.maven.model.Build;
import org.apache.maven.model.BuildBase;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.InputLocationTracker;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginManagement;
import org.apache.maven.model.Profile;
import org.apache.maven.model.ReportPlugin;
import org.apache.maven.model.Reporting;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class PluginVersionPinningValidator implements HygieneValidator {

    static final String RULE_ID = "HM-DEP-005";

    private static final String DEFAULT_GROUP = "org.apache.maven.plugins";

    // versions for these come from maven's own lifecycle bindings, so they move when maven is upgraded
    private static final Set<String> LIFECYCLE_PLUGINS = Set.of(
            "maven-clean-plugin", "maven-compiler-plugin", "maven-deploy-plugin",
            "maven-install-plugin", "maven-jar-plugin", "maven-resources-plugin",
            "maven-site-plugin", "maven-surefire-plugin", "maven-war-plugin",
            "maven-ear-plugin", "maven-ejb-plugin", "maven-rar-plugin", "maven-plugin-plugin"
    );

    private record VersionSources(
            PluginManagement profileManaged,
            PluginManagement rawManaged,
            PluginManagement effectiveManaged,
            List<Plugin> buildPlugins,
            List<Plugin> inheritedBuild,
            List<ReportPlugin> reportingPlugins,
            List<ReportPlugin> inheritedReporting
    ) {
        static VersionSources forMainBuild(PluginManagement rawManaged, PluginManagement effectiveManaged,
                                           List<Plugin> inheritedBuild) {
            return new VersionSources(null, rawManaged, effectiveManaged, null, inheritedBuild, null, null);
        }

        VersionSources forReporting(List<Plugin> mainBuildPlugins, List<ReportPlugin> inheritedReporting) {
            return new VersionSources(profileManaged, rawManaged, effectiveManaged,
                    mainBuildPlugins, inheritedBuild, reportingPlugins, inheritedReporting);
        }

        VersionSources inProfile(PluginManagement profileManaged, List<Plugin> extraBuildPlugins,
                                 List<ReportPlugin> mainReporting) {
            return new VersionSources(profileManaged, rawManaged, effectiveManaged,
                    combine(buildPlugins, extraBuildPlugins), inheritedBuild, mainReporting, inheritedReporting);
        }

        boolean hasPinnedVersion(String ga) {
            return isManagedByUser(profileManaged, ga)
                    || isManagedByUser(rawManaged, ga)
                    || isManagedByUser(effectiveManaged, ga)
                    || hasExplicitVersion(buildPlugins, ga)
                    || isFromParentPom(find(inheritedBuild, ga))
                    || hasExplicitReportVersion(reportingPlugins, ga)
                    || isFromParentPom(findReport(inheritedReporting, ga));
        }

        boolean isManagedByMaven(String ga) {
            return findManaged(effectiveManaged, ga) != null;
        }
    }

    @Override
    public List<Finding> validate(ValidationContext context) {
        Model raw = PomModels.raw(context.getProject());
        Model effective = context.getProject().getModel();

        Build rawBuild = raw.getBuild();
        Build effectiveBuild = effective.getBuild();
        PluginManagement rawManaged = rawBuild != null ? rawBuild.getPluginManagement() : null;
        PluginManagement effectiveManaged = effectiveBuild != null ? effectiveBuild.getPluginManagement() : null;
        List<Plugin> inheritedBuild = effectiveBuild != null ? effectiveBuild.getPlugins() : null;
        List<Plugin> mainBuildPlugins = rawBuild != null ? rawBuild.getPlugins() : null;

        Reporting rawReporting = raw.getReporting();
        Reporting effectiveReporting = effective.getReporting();
        List<ReportPlugin> inheritedReporting = effectiveReporting != null ? effectiveReporting.getPlugins() : null;
        List<ReportPlugin> mainReportingPlugins = rawReporting != null ? rawReporting.getPlugins() : null;

        List<Finding> findings = new ArrayList<>();

        VersionSources buildSources = VersionSources.forMainBuild(rawManaged, effectiveManaged, inheritedBuild);
        // maven resolves reporting plugin versions from <build><plugins> before <pluginManagement>
        VersionSources reportingSources = buildSources.forReporting(mainBuildPlugins, inheritedReporting);

        checkBuildPlugins(context, mainBuildPlugins, buildSources, "", findings);
        checkReportPlugins(context, mainReportingPlugins, reportingSources, " (in <reporting>)", findings);

        if (raw.getProfiles() != null) {
            for (Profile profile : raw.getProfiles()) {
                String label = profileLabel(profile);
                BuildBase profileBuild = profile.getBuild();
                PluginManagement profileManaged = profileBuild != null ? profileBuild.getPluginManagement() : null;
                List<Plugin> profileBuildPlugins = profileBuild != null ? profileBuild.getPlugins() : null;
                if (profileBuild != null) {
                    VersionSources profileSources = buildSources.inProfile(profileManaged, mainBuildPlugins, null);
                    checkBuildPlugins(context, profileBuildPlugins, profileSources, " (in " + label + ")", findings);
                }
                if (profile.getReporting() != null) {
                    VersionSources profileSources = reportingSources.inProfile(
                            profileManaged, profileBuildPlugins, mainReportingPlugins);
                    checkReportPlugins(context, profile.getReporting().getPlugins(), profileSources,
                            " (in " + label + " <reporting>)", findings);
                }
            }
        }

        return List.copyOf(findings);
    }

    private void checkBuildPlugins(ValidationContext context, List<Plugin> plugins,
                                   VersionSources sources, String where, List<Finding> findings) {
        if (plugins == null) return;
        for (Plugin plugin : plugins) {
            Finding finding = checkPlugin(context, plugin.getGroupId(), plugin.getArtifactId(),
                    plugin.getVersion(), plugin, sources, where);
            if (finding != null) findings.add(finding);
        }
    }

    private void checkReportPlugins(ValidationContext context, List<ReportPlugin> plugins,
                                    VersionSources sources, String where, List<Finding> findings) {
        if (plugins == null) return;
        for (ReportPlugin plugin : plugins) {
            Finding finding = checkPlugin(context, plugin.getGroupId(), plugin.getArtifactId(),
                    plugin.getVersion(), plugin, sources, where);
            if (finding != null) findings.add(finding);
        }
    }

    private Finding checkPlugin(ValidationContext context, String rawGroupId, String artifactId, String version,
                                InputLocationTracker locationElement, VersionSources sources, String where) {
        if (!isBlank(version)) return null;

        String groupId = isBlank(rawGroupId) ? DEFAULT_GROUP : rawGroupId;
        String ga = groupId + ":" + artifactId;

        if (sources.hasPinnedVersion(ga)) return null;

        boolean fromMaven = sources.isManagedByMaven(ga)
                || (DEFAULT_GROUP.equals(groupId) && LIFECYCLE_PLUGINS.contains(artifactId));

        return Finding.of(
                fromMaven ? Severity.INFO : Severity.WARNING,
                getClass().getSimpleName(),
                "Plugin without explicit version: " + ga + where
                        + (fromMaven
                            ? " — version is inherited from the Maven distribution and changes when Maven is upgraded."
                            : " — Maven resolves whatever is newest, pin the version for reproducible builds."),
                RULE_ID,
                PomLocations.of(context, locationElement, "")
        );
    }

    private static String profileLabel(Profile profile) {
        return isBlank(profile.getId()) ? "unnamed profile" : "profile '" + profile.getId() + "'";
    }

    private static String coordinates(String rawGroupId, String artifactId) {
        String groupId = isBlank(rawGroupId) ? DEFAULT_GROUP : rawGroupId;
        return groupId + ":" + artifactId;
    }

    private static boolean isManagedByUser(PluginManagement pm, String ga) {
        Plugin managedPlugin = findManaged(pm, ga);
        return managedPlugin != null && !isBlank(managedPlugin.getVersion()) && !isFromSuperPom(managedPlugin);
    }

    private static boolean hasExplicitVersion(List<Plugin> plugins, String ga) {
        if (plugins == null) return false;
        for (Plugin p : plugins) {
            if (coordinates(p.getGroupId(), p.getArtifactId()).equals(ga) && !isBlank(p.getVersion())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasExplicitReportVersion(List<ReportPlugin> plugins, String ga) {
        if (plugins == null) return false;
        for (ReportPlugin p : plugins) {
            if (coordinates(p.getGroupId(), p.getArtifactId()).equals(ga) && !isBlank(p.getVersion())) {
                return true;
            }
        }
        return false;
    }

    private static List<Plugin> combine(List<Plugin> first, List<Plugin> second) {
        if (first == null || first.isEmpty()) return second;
        if (second == null || second.isEmpty()) return first;
        List<Plugin> merged = new ArrayList<>(first.size() + second.size());
        merged.addAll(first);
        merged.addAll(second);
        return merged;
    }

    private static Plugin findManaged(PluginManagement pm, String ga) {
        return pm == null ? null : find(pm.getPlugins(), ga);
    }

    private static Plugin find(List<Plugin> plugins, String ga) {
        if (plugins == null) return null;
        for (Plugin p : plugins) {
            if (coordinates(p.getGroupId(), p.getArtifactId()).equals(ga)) return p;
        }
        return null;
    }

    private static ReportPlugin findReport(List<ReportPlugin> plugins, String ga) {
        if (plugins == null) return null;
        for (ReportPlugin p : plugins) {
            if (coordinates(p.getGroupId(), p.getArtifactId()).equals(ga)) return p;
        }
        return null;
    }

    // only a version written in a pom counts. one maven resolved itself has no location,
    // and the versions of its lifecycle bindings have no line
    private static boolean isFromParentPom(Plugin plugin) {
        return plugin != null && !isBlank(plugin.getVersion()) && hasNonMavenVersionLocation(plugin);
    }

    private static boolean isFromParentPom(ReportPlugin plugin) {
        return plugin != null && !isBlank(plugin.getVersion()) && hasNonMavenVersionLocation(plugin);
    }

    private static boolean hasNonMavenVersionLocation(InputLocationTracker plugin) {
        InputLocation loc = plugin.getLocation("version");
        if (loc == null || loc.getLineNumber() <= 0 || loc.getSource() == null) return false;
        String modelId = loc.getSource().getModelId();
        return modelId != null && !modelId.contains("default-lifecycle-bindings") && !isFromSuperPom(plugin);
    }

    private static boolean isFromSuperPom(InputLocationTracker plugin) {
        InputLocation loc = plugin.getLocation("version");
        if (loc == null || loc.getSource() == null || loc.getSource().getModelId() == null) return false;
        return loc.getSource().getModelId().contains("super-pom");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
