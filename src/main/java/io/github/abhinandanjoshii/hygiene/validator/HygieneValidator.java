package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;

import java.util.List;

public interface HygieneValidator {

    List<Finding> validate(ValidationContext context);

    // repo-wide checks scan the whole tree, so in a reactor they only need to run once at the root
    default ValidationScope scope() {
        return ValidationScope.PER_MODULE;
    }
}
