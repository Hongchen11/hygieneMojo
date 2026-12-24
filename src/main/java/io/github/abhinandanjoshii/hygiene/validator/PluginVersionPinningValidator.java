package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Build;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginManagement;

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
        Build rawBuild = PomModels.raw(context.getProject()).getBuild();
        if (rawBuild == null || rawBuild.getPlugins() == null || rawBuild.getPlugins().isEmpty()) {
            return List.of();
        }

        Build effective = context.getProject().getModel().getBuild();
        PluginManagement managed = effective != null ? effective.getPluginManagement() : null;
        List<Plugin> inherited = effective != null ? effective.getPlugins() : null;

        List<Finding> findings = new ArrayList<>();
        for (Plugin plugin : rawBuild.getPlugins()) {
            if (!isBlank(plugin.getVersion())) continue;

            String groupId = isBlank(plugin.getGroupId()) ? DEFAULT_GROUP : plugin.getGroupId();
            String ga = groupId + ":" + plugin.getArtifactId();

            Plugin managedPlugin = findManaged(managed, ga);
            boolean managedByUser = managedPlugin != null && !isBlank(managedPlugin.getVersion())
                    && !isFromSuperPom(managedPlugin);
            if (managedByUser) continue;

            // a parent pom can set the version in its own <plugins>, maven then merges it into this one
            if (isFromParentPom(find(inherited, ga))) continue;

            boolean fromMaven = managedPlugin != null
                    || (DEFAULT_GROUP.equals(groupId) && LIFECYCLE_PLUGINS.contains(plugin.getArtifactId()));

            findings.add(Finding.of(
                    fromMaven ? Severity.INFO : Severity.WARNING,
                    getClass().getSimpleName(),
                    "Plugin without explicit version: " + ga
                            + (fromMaven
                                ? " — version is inherited from the Maven distribution and changes when Maven is upgraded."
                                : " — Maven resolves whatever is newest, pin the version for reproducible builds."),
                    RULE_ID,
                    PomLocations.of(context, plugin, "")
            ));
        }
        return List.copyOf(findings);
    }

    private static Plugin findManaged(PluginManagement pm, String ga) {
        return pm == null ? null : find(pm.getPlugins(), ga);
    }

    private static Plugin find(List<Plugin> plugins, String ga) {
        if (plugins == null) return null;
        for (Plugin p : plugins) {
            String groupId = isBlank(p.getGroupId()) ? DEFAULT_GROUP : p.getGroupId();
            if ((groupId + ":" + p.getArtifactId()).equals(ga)) return p;
        }
        return null;
    }

    // only a version written in a pom counts. one maven resolved itself has no location,
    // and the versions of its lifecycle bindings have no line
    private static boolean isFromParentPom(Plugin plugin) {
        if (plugin == null || isBlank(plugin.getVersion())) return false;
        InputLocation loc = plugin.getLocation("version");
        if (loc == null || loc.getLineNumber() <= 0 || loc.getSource() == null) return false;
        String modelId = loc.getSource().getModelId();
        return modelId != null && !modelId.contains("default-lifecycle-bindings") && !isFromSuperPom(plugin);
    }

    private static boolean isFromSuperPom(Plugin plugin) {
        InputLocation loc = plugin.getLocation("version");
        if (loc == null || loc.getSource() == null || loc.getSource().getModelId() == null) return false;
        return loc.getSource().getModelId().contains("super-pom");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
