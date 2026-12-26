package io.github.hygienelabs.hygiene.validator;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EntropyUtilsTest {

    static final String RANDOM_40 = "q8Vz3LmR7tKp2XcN9wYb" + "J4hFs6GdT1aE5uIo0PvQ";
    static final String RANDOM_32 = "aB3kR9mN2pQ7sT5vW8xZ1cD4eF6gH0jL";
    static final String HEX_40 = "3f9a1c7e5b2d8046af13ce97b5d2086e4a1f3c9b";
    static final String UUID = "550e8400-e29b-41d4-a716-446655440000";

    @Test
    void singleRepeatedCharacterHasZeroEntropy() {
        assertThat(EntropyUtils.shannonEntropy("aaaa")).isZero();
        assertThat(EntropyUtils.shannonEntropy("xxxxxxxxxxxxxxxx")).isLessThan(1.0);
    }

    @Test
    void twoEquallyFrequentCharactersIsOneBit() {
        assertThat(EntropyUtils.shannonEntropy("aabb")).isCloseTo(1.0, within(1e-9));
    }

    @Test
    void emptyAndNullAreZero() {
        assertThat(EntropyUtils.shannonEntropy("")).isZero();
        assertThat(EntropyUtils.shannonEntropy(null)).isZero();
    }

    @Test
    void randomTokenIsHighEntropy() {
        assertThat(EntropyUtils.shannonEntropy(RANDOM_40)).isGreaterThan(4.5);
    }

    @Test
    void twentyCharStringsCannotReachDefaultThreshold() {
        // log2(20) is the ceiling, regex has to catch short ids like AKIA keys
        assertThat(EntropyUtils.shannonEntropy("AKIA" + "QWERTYUIOPASDFGH")).isLessThan(Math.log(20) / Math.log(2) + 1e-9);
        assertThat(EntropyUtils.findHighEntropyBase64("AKIA" + "QWERTYUIOPASDFGH", 4.5)).isEmpty();
    }

    @Test
    void extractsTokenFromAssignment() {
        assertThat(EntropyUtils.findHighEntropyBase64("token = \"" + RANDOM_32 + "\";", 4.5))
                .containsExactly(RANDOM_32);
    }

    @Test
    void shortRunsAreIgnored() {
        assertThat(EntropyUtils.findHighEntropyBase64("k=aB3kR9mN2pQ7sT5", 1.0)).isEmpty();
    }

    @Test
    void hexDigestIsCaughtByHexScanOnly() {
        assertThat(EntropyUtils.findHighEntropyHex(HEX_40, 4.5)).containsExactly(HEX_40);
        assertThat(EntropyUtils.findHighEntropyBase64(HEX_40, 4.5)).isEmpty();
    }

    @Test
    void uuidIsNotFlagged() {
        assertThat(EntropyUtils.findHighEntropyBase64(UUID, 4.5)).isEmpty();
        assertThat(EntropyUtils.findHighEntropyHex(UUID, 4.5)).isEmpty();
    }

    @Test
    void camelCaseIdentifierIsNotFlagged() {
        assertThat(EntropyUtils.findHighEntropyBase64("ThisIsJustAVeryLongCamelCaseIdentifierName", 4.5)).isEmpty();
    }

    @Test
    void characterSetConstantsAreNotFlagged() {
        assertThat(EntropyUtils.findHighEntropyHex("HEX = \"0123456789abcdefABCDEF\";", 4.5)).isEmpty();
        assertThat(EntropyUtils.findHighEntropyBase64(
                "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/", 4.5)).isEmpty();
    }

    @Test
    void alphabetDetection() {
        assertThat(EntropyUtils.looksLikeAlphabet("xx0123456yy")).isTrue();
        assertThat(EntropyUtils.looksLikeAlphabet(RANDOM_40)).isFalse();
        assertThat(EntropyUtils.looksLikeAlphabet(HEX_40)).isFalse();
    }

    @Test
    void wordPathIsNotFlaggedButBase64WithSlashIs() {
        String path = "org/springframework/boot/task/SimpleAsyncTaskExecutorBuilder.class";
        assertThat(EntropyUtils.findHighEntropyBase64(path, 4.5)).isEmpty();

        String base64WithSlash = "Zt8q/Lm3+Vb7NcX2kR9sWd4Fh6Jp1Ty5Ug0Ae8Qo";
        assertThat(EntropyUtils.findHighEntropyBase64(base64WithSlash, 4.5))
                .containsExactly(base64WithSlash);
    }
}
