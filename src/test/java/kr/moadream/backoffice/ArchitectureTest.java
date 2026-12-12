package kr.moadream.backoffice;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

/**
 * CI 가 막는 코드 규칙. 대상 클래스가 없는 규칙은 통과하고, 분석 대상이 비면 마지막 테스트가 실패한다.
 */
@AnalyzeClasses(packages = "kr.moadream.backoffice", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule 패키지_사이에_순환이_없다 = slices()
            .matching("kr.moadream.backoffice.(*)..")
            .should().beFreeOfCycles()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule LocalDateTime을_쓰지_않는다 = noClasses()
            .should().dependOnClassesThat().belongToAnyOf(LocalDateTime.class)
            .because("시간은 Instant 로 다룬다");

    @ArchTest
    static final ArchRule 현재_시각은_Clock_빈으로만_얻는다 = noClasses()
            .that().doNotHaveFullyQualifiedName("kr.moadream.backoffice.common.CommonConfig")
            .should().callMethodWhere(nowWithoutClock())
            .orShould().callMethodWhere(DescribedPredicate.describe("Clock.system*()",
                    call -> call.getTargetOwner().isEquivalentTo(Clock.class) && call.getName().startsWith("system")))
            .orShould().callMethod(System.class, "currentTimeMillis")
            .orShould().callConstructor(Date.class)
            .because("현재 시각은 Clock 빈을 주입받아 Instant.now(clock), LocalDate.now(clock.withZone(CommonConfig.KST)) 처럼 얻는다");

    @ArchTest
    static final ArchRule 금액_필드는_long이다 = fields()
            .that().haveNameMatching("(?i).*(amount|price)")
            .and().areNotStatic()
            .should().haveRawType(long.class)
            .orShould().haveRawType(Long.class)
            .because("금액은 원 단위 정수다. 이름이 Amount·Price 로 끝나는 필드가 대상이다")
            .allowEmptyShould(true);

    @ArchTest
    static void 분석_대상이_비어_있지_않다(JavaClasses classes) {
        assertThat(classes.contain(BackofficeApplication.class)).isTrue();
    }

    /** java.time 타입의 now(..) 중 Clock 을 받지 않는 것. */
    private static DescribedPredicate<JavaMethodCall> nowWithoutClock() {
        return DescribedPredicate.describe("Clock 을 받지 않는 java.time 의 now(..)", call -> {
            List<JavaClass> params = call.getTarget().getRawParameterTypes();
            return call.getName().equals("now")
                    && call.getTargetOwner().getPackageName().equals("java.time")
                    && !(params.size() == 1 && params.get(0).isEquivalentTo(Clock.class));
        });
    }
}
