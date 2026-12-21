package io.github.abhinandanjoshii.hygiene.spi;

import io.github.abhinandanjoshii.hygiene.validator.ValidationScope;

public abstract class AbstractHygieneRule implements HygieneRule {

    @Override
    public ValidationScope scope() {
        return ValidationScope.PER_MODULE;
    }
}
