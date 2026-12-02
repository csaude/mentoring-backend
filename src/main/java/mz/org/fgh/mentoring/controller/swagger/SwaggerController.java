package mz.org.fgh.mentoring.controller.swagger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.io.IOException;
import java.io.InputStream;

@Controller("/swagger")
@Secured(SecurityRule.IS_ANONYMOUS)
public class SwaggerController {

    @Operation(summary = "Return the OpenAPI specification as JSON (converted from the generated YAML)")
    @ApiResponse(content = @Content(mediaType = MediaType.APPLICATION_JSON))
    @Tag(name = "Swagger")
    @Get(value = "/swagger.json", produces = MediaType.APPLICATION_JSON)
    public String getSwaggerJson() {
        try (InputStream inputStream = getClass().getResourceAsStream("/META-INF/swagger/mentoring-rest-api-0.1.yml")) {
            ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());
            ObjectMapper jsonMapper = new ObjectMapper();
            Object yamlData = yamlMapper.readValue(inputStream, Object.class);
            return jsonMapper.writeValueAsString(yamlData);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Swagger file", e);
        }
    }
}
