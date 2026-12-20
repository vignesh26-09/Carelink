package com.learning.carelink;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RestController;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;
import static org.assertj.core.api.Assertions.assertThat;

class ArchitectureTest {
    private static final String ROOT="com.learning.carelink";

    @Test void controllersUseApplicationServicesAndDtoContracts() {
        var classes=new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages(ROOT);
        noClasses().that().areAnnotatedWith(RestController.class).should()
            .dependOnClassesThat().haveSimpleNameEndingWith("Repository").check(classes);
        classes().that().areAnnotatedWith(RestController.class).should().resideInAPackage("..api..").check(classes);
        classes.stream().filter(c->c.isAnnotatedWith(RestController.class)).forEach(c-> {
            for(var method:c.reflect().getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())) continue;
                assertThat(hasEntity(method.getGenericReturnType(),new HashSet<>()))
                    .as("%s return type",method).isFalse();
                for(Type parameter:method.getGenericParameterTypes())
                    assertThat(hasEntity(parameter,new HashSet<>())).as("%s parameter",method).isFalse();
            }
        });
    }

    @Test void applicationServicesAccessRepositoriesOnlyWithinTheirFeature() {
        var classes=new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages(ROOT);
        classes().that().resideInAnyPackage("..application..","..common.security..","..infra..")
            .should(new ArchCondition<JavaClass>("access repositories only within the owning feature") {
                @Override public void check(JavaClass origin,ConditionEvents events) {
                    String feature=feature(origin);
                    for(var dependency:origin.getDirectDependenciesFromSelf()) {
                        var target=dependency.getTargetClass();
                        if(target.getName().startsWith(ROOT+".") && target.getSimpleName().endsWith("Repository")
                                && !feature.equals(feature(target))) {
                            events.add(SimpleConditionEvent.violated(origin,dependency.getDescription()));
                        }
                    }
                }
            }).check(classes);
    }

    private static String feature(JavaClass type) {
        String name=type.getPackageName();
        return name.substring(ROOT.length()+1).split("[.]")[0];
    }

    private static boolean hasEntity(Type type,Set<Type> visited) {
        if (!visited.add(type)) return false;
        if (type instanceof ParameterizedType generic)
            return hasEntity(generic.getRawType(),visited)
                || Arrays.stream(generic.getActualTypeArguments()).anyMatch(t->hasEntity(t,visited));
        if (!(type instanceof Class<?> cls)) return false;
        if (cls.isAnnotationPresent(Entity.class)) return true;
        if (cls.isArray()) return hasEntity(cls.getComponentType(),visited);
        if (cls.isRecord()) return Arrays.stream(cls.getRecordComponents()).anyMatch(c->hasEntity(c.getGenericType(),visited));
        return false;
    }
}
