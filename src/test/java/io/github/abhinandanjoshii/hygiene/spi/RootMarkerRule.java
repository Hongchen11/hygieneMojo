package io.github.abhinandanjoshii.hygiene.spi;

import io.github.abhinandanjoshii.hygiene.validator.ValidationScope;

public class RootMarkerRule extends MarkerRule {

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }
}
