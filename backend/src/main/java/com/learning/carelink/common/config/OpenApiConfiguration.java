package com.learning.carelink.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods=false)
@OpenAPIDefinition(info=@Info(title="CareLink API",version="1",description="CareLink hospital, doctor and patient workflows"))
@SecurityScheme(name="bearerAuth",type=SecuritySchemeType.HTTP,scheme="bearer",bearerFormat="JWT")
public class OpenApiConfiguration {
    @org.springframework.context.annotation.Bean
    org.springdoc.core.customizers.OpenApiCustomizer endpointSecurity() {
        return api -> api.getPaths().forEach((path,item) -> item.readOperationsMap().forEach((method,operation) -> {
            if (path.startsWith("/api/") && !com.learning.carelink.common.security.PublicEndpoints.matches(method.name(),path))
                operation.addSecurityItem(new io.swagger.v3.oas.models.security.SecurityRequirement().addList("bearerAuth"));
        }));
    }
}
