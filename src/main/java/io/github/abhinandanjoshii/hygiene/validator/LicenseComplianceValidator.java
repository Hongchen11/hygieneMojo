package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.HygieneConfiguration;
import io.github.abhinandanjoshii.hygiene.model.Severity;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.License;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class LicenseComplianceValidator implements HygieneValidator {

    static final String MISSING = "HM-LIC-001";
    static final String DENIED = "HM-LIC-002";
    static final String UNKNOWN = "HM-LIC-003";

    @Override
    public List<Finding> validate(ValidationContext context) {
        HygieneConfiguration cfg = context.getConfiguration();
        if (!cfg.isValidateLicenses()) return List.of();

        Set<String> allowed = normalizeAll(cfg.getAllowedLicenses());
        Set<String> denied = normalizeAll(cfg.getDeniedLicenses());
        LocalRepositoryPoms poms = new LocalRepositoryPoms(context.getLocalRepositoryDir());

        List<Finding> findings = new ArrayList<>();
        for (Dependency dep : context.getProject().getDependencies()) {
            // test dependencies are not distributed, modules of this build carry the project's own license
            if ("test".equalsIgnoreCase(dep.getScope()) || context.isReactorModule(dep)) continue;

            Finding finding = check(context, dep, poms, allowed, denied);
            if (finding != null) findings.add(finding);
        }
        return List.copyOf(findings);
    }

    private Finding check(ValidationContext context, Dependency dep, LocalRepositoryPoms poms,
                          Set<String> allowed, Set<String> denied) {
        String coords = dep.getGroupId() + ":" + dep.getArtifactId() + ":" + dep.getVersion();

        Optional<List<License>> declared = poms.licenses(dep.getGroupId(), dep.getArtifactId(), dep.getVersion());
        if (declared.isEmpty()) {
            return finding(context, dep, Severity.WARNING, UNKNOWN, "License could not be determined: " + coords
                    + " — its POM (or a parent POM) is not in the local repository yet."
                    + " Run the check after dependencies are resolved, for example in the verify phase.");
        }

        List<String> licenses = declared.get().stream()
                .map(l -> LicenseNames.normalize(l.getName(), l.getUrl()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (licenses.isEmpty()) {
            return finding(context, dep, Severity.WARNING, MISSING,
                    "No license declared: " + coords + " — neither its POM nor a parent POM has a <licenses> entry.");
        }

        // several licenses in a pom mean the user may pick one, so a denied one only matters if there is no other
        List<String> usable = licenses.stream().filter(l -> !denied.contains(lower(l))).toList();
        if (usable.isEmpty()) {
            return finding(context, dep, Severity.ERROR, DENIED,
                    "Denied license: " + coords + " is licensed under " + String.join(" or ", licenses) + ".");
        }

        if (!allowed.isEmpty()) {
            if (usable.stream().anyMatch(l -> allowed.contains(lower(l)))) return null;
            return finding(context, dep, Severity.WARNING, UNKNOWN,
                    "License not in the allowed list: " + coords + " is licensed under "
                            + String.join(" or ", usable) + ".");
        }

        if (usable.stream().noneMatch(LicenseNames::isKnown)) {
            return finding(context, dep, Severity.WARNING, UNKNOWN,
                    "Unrecognized license: " + coords + " declares \"" + String.join("\" or \"", usable)
                            + "\" — review it and add that name to allowedLicenses or deniedLicenses.");
        }
        return null;
    }

    private Finding finding(ValidationContext context, Dependency dep, Severity severity,
                            String ruleId, String message) {
        return Finding.of(severity, getClass().getSimpleName(), message, ruleId, PomLocations.of(context, dep, ""));
    }

    private static Set<String> normalizeAll(List<String> names) {
        return names.stream()
                .map(n -> LicenseNames.normalize(n, null))
                .filter(Objects::nonNull)
                .map(LicenseComplianceValidator::lower)
                .collect(Collectors.toSet());
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
