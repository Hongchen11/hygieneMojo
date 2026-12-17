package io.github.abhinandanjoshii.hygiene.validator;

import io.github.abhinandanjoshii.hygiene.model.Finding;
import io.github.abhinandanjoshii.hygiene.model.ValidationContext;
import java.util.List;

public interface HygieneValidator {
    List<Finding> validate(ValidationContext context);
}
