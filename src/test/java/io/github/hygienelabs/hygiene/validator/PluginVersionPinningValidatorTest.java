package io.github.hygienelabs.hygiene.validator;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.FindingLocation;
import io.github.hygienelabs.hygiene.model.Severity;
import org.apache.maven.model.Build;
import org.apache.maven.model.BuildBase;
import org.apache.maven.model.InputLocation;
import org.apache.maven.model.InputSource;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginManagement;
import org.apache.maven.model.Profile;
import org.apache.maven.model.ReportPlugin;
import org.apache.maven.model.Reporting;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static io.github.hygienelabs.hygiene.TestProjects.context;
import static io.github.hygienelabs.hygiene.TestProjects.locationIn;
import static io.github.hygienelabs.hygiene.TestProjects.project;
import static org.assertj.core.api.Assertions.assertThat;

class PluginVersionPinningValidatorTest {

    @TempDir
    Path root;

    private final PluginVersionPinningValidator validator = new PluginVersionPinningValidator();
    private MavenProject project;
    private Model raw;

    @BeforeEach
    void setUp() {
        project = project(root);
        raw = new Model();
        raw.setBuild(new Build());
        project.setOriginalModel(raw);
    }

    private static Plugin plugin(String groupId, String artifactId, String version) {
        Plugin p = new Plugin();
        p.setGroupId(groupId);
        p.setArtifactId(artifactId);
        p.setVersion(version);
        return p;
    }

    private List<Finding> run(Plugin... plugins) {
        for (Plugin p : plugins) raw.getBuild().addPlugin(p);
        return validator.validate(context(project));
    }

    private void manage(Plugin p) {
        Build effective = project.getBuild();
        if (effective.getPluginManagement() == null) effective.setPluginManagement(new PluginManagement());
        effective.getPluginManagement().addPlugin(p);
    }

    @Test
    void noBuildSectionPasses() {
        raw.setBuild(null);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void versionedPluginsPass() {
        assertThat(run(
                plugin("org.apache.maven.plugins", "maven-compiler-plugin", "3.16.0"),
                plugin("org.jacoco", "jacoco-maven-plugin", "0.8.16")
        )).isEmpty();
    }

    @Test
    void thirdPartyPluginWithoutVersionIsWarning() {
        assertThat(run(plugin("org.jacoco", "jacoco-maven-plugin", null))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-DEP-005");
            assertThat(f.message()).contains("org.jacoco:jacoco-maven-plugin");
        });
    }

    @Test
    void blankVersionIsWarning() {
        assertThat(run(plugin("com.example", "thing-maven-plugin", "  ")))
                .extracting(Finding::severity)
                .containsExactly(Severity.WARNING);
    }

    @Test
    void lifecyclePluginWithoutVersionIsInfo() {
        assertThat(run(plugin(null, "maven-jar-plugin", null))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.INFO);
            assertThat(f.message()).contains("org.apache.maven.plugins:maven-jar-plugin");
        });
    }

    @Test
    void lifecycleNameFromOtherGroupIsStillWarning() {
        assertThat(run(plugin("com.example", "maven-jar-plugin", null)))
                .extracting(Finding::severity)
                .containsExactly(Severity.WARNING);
    }

    @Test
    void versionManagedByParentPasses() {
        manage(plugin("org.springframework.boot", "spring-boot-maven-plugin", "3.4.0"));

        assertThat(run(plugin("org.springframework.boot", "spring-boot-maven-plugin", null))).isEmpty();
    }

    private static InputLocation versionIn(String modelId) {
        InputSource source = new InputSource();
        source.setModelId(modelId);
        return new InputLocation(20, 22, source);
    }

    @Test
    void versionInThePluginsOfTheParentPasses() {
        Plugin fromParent = plugin("org.codehaus.mojo", "exec-maven-plugin", "3.5.0");
        fromParent.setLocation("version", versionIn("com.example:parent:1.0"));
        project.getBuild().addPlugin(fromParent);

        assertThat(run(plugin("org.codehaus.mojo", "exec-maven-plugin", null))).isEmpty();
    }

    @Test
    void versionMavenResolvedItselfIsStillWarning() {
        // what maven leaves in the model after it picked the newest version, nobody wrote it down
        project.getBuild().addPlugin(plugin("org.codehaus.mojo", "exec-maven-plugin", "3.6.0"));

        assertThat(run(plugin("org.codehaus.mojo", "exec-maven-plugin", null)))
                .extracting(Finding::severity)
                .containsExactly(Severity.WARNING);
    }

    @Test
    void versionInThePluginsOfTheSuperPomIsStillInfo() {
        Plugin fromSuperPom = plugin("org.apache.maven.plugins", "maven-jar-plugin", "3.4.1");
        fromSuperPom.setLocation("version", versionIn("org.apache.maven:maven-model-builder:3.9.11:super-pom"));
        project.getBuild().addPlugin(fromSuperPom);

        assertThat(run(plugin(null, "maven-jar-plugin", null)))
                .extracting(Finding::severity)
                .containsExactly(Severity.INFO);
    }

    @Test
    void versionFromTheLifecycleBindingsIsStillInfo() {
        // how maven 3.9 marks the versions it adds for the default lifecycle
        InputSource bindings = new InputSource();
        bindings.setModelId("org.apache.maven:maven-core:3.9.11:default-lifecycle-bindings");
        Plugin fromMaven = plugin("org.apache.maven.plugins", "maven-jar-plugin", "3.4.1");
        fromMaven.setLocation("version", new InputLocation(-1, -1, bindings));
        project.getBuild().addPlugin(fromMaven);

        assertThat(run(plugin(null, "maven-jar-plugin", null)))
                .extracting(Finding::severity)
                .containsExactly(Severity.INFO);
    }

    @Test
    void versionManagedBySuperPomIsInfo() {
        Plugin managed = plugin("org.apache.maven.plugins", "maven-dependency-plugin", "3.7.0");
        InputSource superPom = new InputSource();
        superPom.setModelId("org.apache.maven:maven-model-builder:3.9.11:super-pom");
        managed.setLocation("version", new InputLocation(50, 9, superPom));
        manage(managed);

        assertThat(run(plugin(null, "maven-dependency-plugin", null)))
                .extracting(Finding::severity)
                .containsExactly(Severity.INFO);
    }

    @Test
    void pointsAtPluginDeclaration() {
        Plugin p = plugin("org.jacoco", "jacoco-maven-plugin", null);
        p.setLocation("", locationIn(root.resolve("pom.xml"), 88));

        assertThat(run(p)).singleElement()
                .satisfies(f -> assertThat(f.location()).isEqualTo(FindingLocation.at("pom.xml", 88)));
    }

    private static ReportPlugin reportPlugin(String groupId, String artifactId, String version) {
        ReportPlugin p = new ReportPlugin();
        p.setGroupId(groupId);
        p.setArtifactId(artifactId);
        p.setVersion(version);
        return p;
    }

    @Test
    void reportingPluginWithoutVersionIsWarning() {
        raw.setBuild(null);
        Reporting reporting = new Reporting();
        ReportPlugin javadoc = reportPlugin("org.apache.maven.plugins", "maven-javadoc-plugin", null);
        javadoc.setLocation("", locationIn(root.resolve("pom.xml"), 42));
        reporting.addPlugin(javadoc);
        raw.setReporting(reporting);

        assertThat(validator.validate(context(project))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-DEP-005");
            assertThat(f.message()).contains("org.apache.maven.plugins:maven-javadoc-plugin").contains("<reporting>");
            assertThat(f.location()).isEqualTo(FindingLocation.at("pom.xml", 42));
        });
    }

    @Test
    void reportingPluginWithExplicitOrManagedVersionPasses() {
        manage(plugin("org.apache.maven.plugins", "maven-javadoc-plugin", "3.12.0"));
        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin("org.apache.maven.plugins", "maven-javadoc-plugin", null));
        reporting.addPlugin(reportPlugin("org.apache.maven.plugins", "maven-project-info-reports-plugin", "3.9.0"));
        raw.setReporting(reporting);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profilePluginWithoutVersionNamesProfile() {
        raw.setBuild(null);
        Profile release = new Profile();
        release.setId("release");
        BuildBase build = new BuildBase();
        Plugin gpg = plugin("org.apache.maven.plugins", "maven-gpg-plugin", null);
        gpg.setLocation("", locationIn(root.resolve("pom.xml"), 120));
        build.addPlugin(gpg);
        release.setBuild(build);
        raw.addProfile(release);

        assertThat(validator.validate(context(project))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.ruleId()).isEqualTo("HM-DEP-005");
            assertThat(f.message()).contains("org.apache.maven.plugins:maven-gpg-plugin").contains("profile 'release'");
            assertThat(f.location()).isEqualTo(FindingLocation.at("pom.xml", 120));
        });
    }

    @Test
    void profilePluginManagedInMainBuildOrProfileItselfPasses() {
        manage(plugin("org.apache.maven.plugins", "maven-gpg-plugin", "3.2.8"));
        raw.getBuild().addPlugin(plugin("org.apache.maven.plugins", "maven-surefire-plugin", "3.7.0"));

        Profile release = new Profile();
        release.setId("release");
        BuildBase build = new BuildBase();
        PluginManagement profilePm = new PluginManagement();
        profilePm.addPlugin(plugin("org.apache.maven.plugins", "maven-source-plugin", "3.5.0"));
        build.setPluginManagement(profilePm);
        build.addPlugin(plugin("org.apache.maven.plugins", "maven-gpg-plugin", null));
        build.addPlugin(plugin("org.apache.maven.plugins", "maven-source-plugin", null));
        build.addPlugin(plugin("org.apache.maven.plugins", "maven-surefire-plugin", null));
        release.setBuild(build);
        raw.addProfile(release);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profilePluginManagementDoesNotCoverOtherProfilesOrMainBuild() {
        Profile release = new Profile();
        release.setId("release");
        BuildBase build = new BuildBase();
        PluginManagement profilePm = new PluginManagement();
        profilePm.addPlugin(plugin("org.apache.maven.plugins", "maven-gpg-plugin", "3.2.8"));
        build.setPluginManagement(profilePm);
        release.setBuild(build);
        raw.addProfile(release);

        assertThat(run(plugin("org.apache.maven.plugins", "maven-gpg-plugin", null)))
                .extracting(Finding::severity)
                .containsExactly(Severity.WARNING);
    }

    @Test
    void profileReportingPluginWithoutVersionNamesProfile() {
        Profile site = new Profile();
        site.setId("site");
        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        site.setReporting(reporting);
        raw.addProfile(site);

        assertThat(validator.validate(context(project))).singleElement().satisfies(f -> {
            assertThat(f.severity()).isEqualTo(Severity.WARNING);
            assertThat(f.message())
                    .contains("org.apache.maven.plugins:maven-javadoc-plugin")
                    .contains("profile 'site'")
                    .contains("<reporting>");
        });
    }

    @Test
    void reportingPluginVersionInheritedFromParentPasses() {
        Reporting effectiveReporting = new Reporting();
        ReportPlugin fromParent = reportPlugin("org.apache.maven.plugins", "maven-javadoc-plugin", "3.12.0");
        fromParent.setLocation("version", versionIn("com.example:parent:1.0"));
        effectiveReporting.addPlugin(fromParent);
        project.getModel().setReporting(effectiveReporting);

        Reporting rawReporting = new Reporting();
        rawReporting.addPlugin(reportPlugin("org.apache.maven.plugins", "maven-javadoc-plugin", null));
        raw.setReporting(rawReporting);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void reportingPluginVersionFromMainBuildPasses() {
        raw.getBuild().addPlugin(plugin(null, "maven-javadoc-plugin", "3.12.0"));
        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        raw.setReporting(reporting);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profileReportingPluginVersionFromMainBuildPasses() {
        raw.getBuild().addPlugin(plugin(null, "maven-javadoc-plugin", "3.12.0"));

        Profile site = new Profile();
        site.setId("site");
        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        site.setReporting(reporting);
        raw.addProfile(site);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profileReportingPluginVersionFromSameProfileBuildPasses() {
        raw.setBuild(null);

        Profile site = new Profile();
        site.setId("site");
        BuildBase build = new BuildBase();
        build.addPlugin(plugin(null, "maven-javadoc-plugin", "3.12.0"));
        site.setBuild(build);
        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        site.setReporting(reporting);
        raw.addProfile(site);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profileReportingPluginFindsVersionInMainBuildWhenProfileBuildHasNoVersion() {
        raw.getBuild().addPlugin(plugin(null, "maven-javadoc-plugin", "3.12.0"));

        Profile site = new Profile();
        site.setId("site");
        BuildBase build = new BuildBase();
        build.addPlugin(plugin(null, "maven-javadoc-plugin", null));
        site.setBuild(build);
        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        site.setReporting(reporting);
        raw.addProfile(site);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profileBuildPluginDoesNotCoverOtherProfilesOrMainReporting() {
        raw.setBuild(null);

        Profile release = new Profile();
        release.setId("release");
        BuildBase releaseBuild = new BuildBase();
        releaseBuild.addPlugin(plugin(null, "maven-javadoc-plugin", "3.12.0"));
        release.setBuild(releaseBuild);
        raw.addProfile(release);

        Reporting mainReporting = new Reporting();
        mainReporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        raw.setReporting(mainReporting);

        Profile site = new Profile();
        site.setId("site");
        Reporting siteReporting = new Reporting();
        siteReporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        site.setReporting(siteReporting);
        raw.addProfile(site);

        assertThat(validator.validate(context(project)))
                .hasSize(2)
                .allSatisfy(f -> assertThat(f.severity()).isEqualTo(Severity.WARNING));
    }

    @Test
    void reportingPluginVersionFromParentBuildPasses() {
        Plugin fromParent = plugin("org.apache.maven.plugins", "maven-javadoc-plugin", "3.12.0");
        fromParent.setLocation("version", versionIn("com.example:parent:1.0"));
        project.getBuild().addPlugin(fromParent);

        Reporting reporting = new Reporting();
        reporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        raw.setReporting(reporting);

        assertThat(validator.validate(context(project))).isEmpty();
    }

    @Test
    void profileReportingPluginVersionFromMainReportingPasses() {
        Reporting mainReporting = new Reporting();
        mainReporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", "3.12.0"));
        raw.setReporting(mainReporting);

        Profile site = new Profile();
        site.setId("site");
        Reporting siteReporting = new Reporting();
        siteReporting.addPlugin(reportPlugin(null, "maven-javadoc-plugin", null));
        site.setReporting(siteReporting);
        raw.addProfile(site);

        assertThat(validator.validate(context(project))).isEmpty();
    }
}
