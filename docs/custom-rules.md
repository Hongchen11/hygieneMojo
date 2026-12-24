# Custom rules

Write your own rule, put it in a jar, and add the jar to the plugin's `<dependencies>`.

```java
public class ArtifactIdRule extends AbstractHygieneRule {

    @Override
    public String ruleId() {
        return "ACME-001";
    }

    @Override
    public String displayName() {
        return "Artifact id prefix";
    }

    @Override
    public List<Finding> evaluate(ValidationContext context) {
        String artifactId = context.getProject().getArtifactId();
        if (artifactId.startsWith("acme-")) return List.of();
        return List.of(Finding.of(Severity.ERROR, displayName(),
                "artifactId must start with acme-: " + artifactId, ruleId(), FindingLocation.file("pom.xml")));
    }
}
```

1. In the rule's project, add `hygiene-maven-plugin` and `maven-core` as `provided` dependencies.
2. List the class name in `src/main/resources/META-INF/services/io.github.abhinandanjoshii.hygiene.spi.HygieneRule`.
3. Add the jar to the plugin:

```xml
<plugin>
    <groupId>io.github.abhinandanjoshii</groupId>
    <artifactId>hygiene-maven-plugin</artifactId>
    <version>0.7.3</version>
    <dependencies>
        <dependency>
            <groupId>com.acme</groupId>
            <artifactId>acme-hygiene-rules</artifactId>
            <version>1.0.0</version>
        </dependency>
    </dependencies>
</plugin>
```

Findings appear under the rule's `displayName()` in the log and in both reports. Rules run in every module. Override `scope()` to return `ROOT_ONLY` for repository-wide rules. `spi.FileUtils` has helpers for scanning files. If a rule throws, the error is logged and the build continues. [src/it/custom-rule](../src/it/custom-rule) is a complete example.
