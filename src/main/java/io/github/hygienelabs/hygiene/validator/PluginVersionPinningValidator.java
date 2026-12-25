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

        checkBuildPlugins(context, mainBuildPlugins, null, rawManaged, effectiveManaged,
                inheritedBuild, null, "", findings);
        checkReportPlugins(context, mainReportingPlugins, null, rawManaged, effectiveManaged,
                inheritedReporting, null, " (in <reporting>)", findings);

        if (raw.getProfiles() != null) {
            for (Profile profile : raw.getProfiles()) {
                String label = profileLabel(profile);
                BuildBase profileBuild = profile.getBuild();
                PluginManagement profileManaged = profileBuild != null ? profileBuild.getPluginManagement() : null;
                if (profileBuild != null) {
                    checkBuildPlugins(context, profileBuild.getPlugins(), profileManaged, rawManaged, effectiveManaged,
                            inheritedBuild, mainBuildPlugins, " (in " + label + ")", findings);
                }
                if (profile.getReporting() != null) {
                    checkReportPlugins(context, profile.getReporting().getPlugins(), profileManaged, rawManaged,
                            effectiveManaged, inheritedReporting, mainReportingPlugins,
                            " (in " + label + " <reporting>)", findings);
                }
            }
        }

        return List.copyOf(findings);
    }

    private void checkBuildPlugins(ValidationContext context, List<Plugin> plugins,
                                   PluginManagement profileManaged, PluginManagement rawManaged,
                                   PluginManagement effectiveManaged, List<Plugin> inherited,
                                   List<Plugin> mainPlugins, String where, List<Finding> findings) {
        if (plugins == null) return;
        for (Plugin plugin : plugins) {
            String ga = coordinates(plugin.getGroupId(), plugin.getArtifactId());
            boolean inheritedOrPinnedInMain = isFromParentPom(find(inherited, ga))
                    || hasExplicitVersion(find(mainPlugins, ga));
            checkPlugin(context, plugin.getGroupId(), plugin.getArtifactId(), plugin.getVersion(),
                    plugin, profileManaged, rawManaged, effectiveManaged, inheritedOrPinnedInMain, where, findings);
        }
    }

    private void checkReportPlugins(ValidationContext context, List<ReportPlugin> plugins,
                                    PluginManagement profileManaged, PluginManagement rawManaged,
                                    PluginManagement effectiveManaged, List<ReportPlugin> inherited,
                                    List<ReportPlugin> mainPlugins, String where, List<Finding> findings) {
        if (plugins == null) return;
        for (ReportPlugin plugin : plugins) {
            String ga = coordinates(plugin.getGroupId(), plugin.getArtifactId());
            ReportPlugin fromEffective = findReport(inherited, ga);
            ReportPlugin fromMain = findReport(mainPlugins, ga);
            boolean inheritedOrPinnedInMain = isFromParentPom(fromEffective)
                    || (fromMain != null && !isBlank(fromMain.getVersion()));
            checkPlugin(context, plugin.getGroupId(), plugin.getArtifactId(), plugin.getVersion(),
                    plugin, profileManaged, rawManaged, effectiveManaged, inheritedOrPinnedInMain, where, findings);
        }
    }

    private void checkPlugin(ValidationContext context, String rawGroupId, String artifactId, String version,
                             InputLocationTracker locationElement, PluginManagement profileManaged,
                             PluginManagement rawManaged, PluginManagement effectiveManaged,
                             boolean inheritedFromParentOrMain, String where, List<Finding> findings) {
        if (!isBlank(version)) return;

        String groupId = isBlank(rawGroupId) ? DEFAULT_GROUP : rawGroupId;
        String ga = groupId + ":" + artifactId;

        if (isManagedByUser(profileManaged, ga)
                || isManagedByUser(rawManaged, ga)
                || isManagedByUser(effectiveManaged, ga)) {
            return;
        }
        if (inheritedFromParentOrMain) return;

        boolean fromMaven = findManaged(effectiveManaged, ga) != null
                || (DEFAULT_GROUP.equals(groupId) && LIFECYCLE_PLUGINS.contains(artifactId));

        findings.add(Finding.of(
                fromMaven ? Severity.INFO : Severity.WARNING,
                getClass().getSimpleName(),
                "Plugin without explicit version: " + ga + where
                        + (fromMaven
                            ? " — version is inherited from the Maven distribution and changes when Maven is upgraded."
                            : " — Maven resolves whatever is newest, pin the version for reproducible builds."),
                RULE_ID,
                PomLocations.of(context, locationElement, "")
        ));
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

    private static boolean hasExplicitVersion(Plugin plugin) {
        return plugin != null && !isBlank(plugin.getVersion());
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
