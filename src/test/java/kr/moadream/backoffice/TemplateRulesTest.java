package kr.moadream.backoffice;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 템플릿 규칙.
 */
class TemplateRulesTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");

    @Test
    void 이스케이프하지_않는_출력을_쓰지_않는다() throws IOException {
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            List<Path> templates = files.filter(Files::isRegularFile).toList();
            assertThat(templates).as("템플릿이 있어야 검사한다").isNotEmpty();
            for (Path template : templates) {
                // th:utext·data-th-utext(대소문자 무관), 인라인 [(...)], 전처리 __${...}__
                assertThat(Files.readString(template))
                        .as("%s 에 이스케이프하지 않는 출력이나 전처리. th:text, [[...]] 로 쓴다", template)
                        .doesNotContainPattern("(?i)th[:-]utext|\\[\\(|__[$*#@~]\\{");
            }
        }
    }
}
