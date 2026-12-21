package io.github.abhinandanjoshii.hygiene.spi;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import io.github.abhinandanjoshii.hygiene.validator.ValidationScope;

import java.util.List;

public interface HygieneRule {

    String ruleId();

    String displayName();

    ValidationScope scope();

    List<Finding> evaluate(ValidationContext context);
}
