package io.github.hygienelabs.hygiene.spi;

import io.github.hygienelabs.hygiene.model.Finding;
import io.github.hygienelabs.hygiene.model.ValidationContext;
import io.github.hygienelabs.hygiene.validator.ValidationScope;

import java.util.List;

public interface HygieneRule {

    String ruleId();

    String displayName();

    ValidationScope scope();

    List<Finding> evaluate(ValidationContext context);
}
