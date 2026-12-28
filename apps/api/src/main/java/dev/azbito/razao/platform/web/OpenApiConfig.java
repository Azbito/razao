package dev.azbito.razao.platform.web;

import java.lang.annotation.Annotation;
import java.lang.reflect.RecordComponent;
import java.time.YearMonth;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.JavaType;

import dev.azbito.razao.platform.errors.ErrorCode;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.jackson.TypeNameResolver;
import io.swagger.v3.core.util.Json31;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Contrato OpenAPI, gerado do código. {@code docs/openapi.json} é uma cópia dele, conferida por
 * {@code OpenApiIT}, e o web gera os tipos TypeScript a partir dessa cópia.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    static {
        Schema<String> month = new Schema<>();
        month.addType("string");
        month.setPattern("\\d{4}-\\d{2}");
        month.setExample("2027-03");
        SpringDocUtils.getConfig().replaceWithSchema(YearMonth.class, month);
    }

    @Bean
    OpenAPI contract() {
        return new OpenAPI()
            .info(new Info().title("Razão API").version("1").description("""
                Sistema contábil para escritórios de contabilidade, com CBS e IBS calculados pela **Calculadora de Tributos \
                oficial da Receita Federal**.

                - Autenticação: JWT do Keycloak (realm `razao`). O claim `tenant_id` define o escritório; quem separa os dados \
                é o Row Level Security do PostgreSQL.
                - Permissão: cada pessoa tem uma função no escritório e as empresas que atende. Veja `GET /api/me`.
                - Erros no formato RFC 9457 (Problem Details), com `code` estável (ex.: `CTB-002`). O texto vem em pt-BR, en \
                ou es, conforme o `Accept-Language`. A lista está em `GET /api/error-codes`.
                - Reenvio sem repetir: mande `Idempotency-Key` nas escritas em JSON. O mesmo pedido com a mesma chave recebe \
                a mesma resposta.
                - Lançamentos contábeis nascem dos documentos de forma assíncrona e podem levar alguns segundos."""))
            .components(new Components()
                .addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
            .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }

    /** Todo erro sai no mesmo formato. */
    private static Schema<?> problem() {
        Schema<Object> fieldError = object("field", "message");
        fieldError.addProperty("field", string("Caminho do campo no pedido, ex.: items[0].unitPrice"));
        fieldError.addProperty("message", string(null));
        Schema<Object> problem = object("title", "status", "detail", "code");
        problem.addProperty("type", string(null));
        problem.addProperty("title", string(null));
        Schema<Integer> status = new Schema<>();
        status.addType("integer");
        problem.addProperty("status", status);
        problem.addProperty("detail", string("O que houve e o que fazer, no idioma do Accept-Language"));
        problem.addProperty("instance", string(null));
        Schema<Object> code = string("Código estável, ver GET /api/error-codes");
        code.setEnum(Arrays.stream(ErrorCode.values()).<Object>map(ErrorCode::code).toList());
        problem.addProperty("code", code);
        problem.addProperty("field", string("Campo que causou o erro, quando é um só"));
        problem.addProperty("errors", array(fieldError, "Só em GER-001: todos os campos inválidos"));
        problem.addProperty("details", array(new Schema<>(), "O que veio do órgão que recusou: calculadora da Receita ou SEFAZ"));
        return problem;
    }

    private static Schema<Object> object(String... required) {
        Schema<Object> schema = new Schema<>();
        schema.addType("object");
        schema.setRequired(List.of(required));
        return schema;
    }

    private static Schema<Object> string(@Nullable String description) {
        Schema<Object> schema = new Schema<>();
        schema.addType("string");
        schema.setDescription(description);
        return schema;
    }

    private static Schema<Object> array(Schema<?> items, String description) {
        Schema<Object> schema = new Schema<>();
        schema.addType("array");
        schema.setItems(items);
        schema.setDescription(description);
        return schema;
    }

    @Bean
    GlobalOpenApiCustomizer problemResponses() {
        var content = new Content().addMediaType("application/problem+json",
            new io.swagger.v3.oas.models.media.MediaType().schema(new Schema<>().$ref("#/components/schemas/Problem")));
        return api -> {
            // Aqui, e não no contract(): o springdoc descarta antes o tipo que nenhuma rota cita.
            api.getComponents().addSchemas("Problem", problem());
            api.getPaths().values().stream().flatMap(path -> path.readOperations().stream())
                .forEach(operation -> operation.getResponses()
                    .addApiResponse("default", new ApiResponse().description("Erro").content(content)));
        };
    }

    /** {@code invoice_cancel} em vez de {@code cancel_1}: o nome não muda quando nasce outra rota. */
    @Bean
    OperationCustomizer stableOperationIds() {
        return (operation, handler) -> {
            String controller = handler.getBeanType().getSimpleName().replaceFirst("Controller$", "");
            operation.setOperationId(StringUtils.uncapitalize(controller) + "_" + handler.getMethod().getName());
            return operation;
        };
    }

    /** Vários registros se chamam View ou Line. Com o nome da classe de fora, um não apaga o outro no contrato. */
    @Bean
    ModelResolver modelResolver() {
        return new ModelResolver(Json31.mapper(), new TypeNameResolver() {
            @Override
            protected String getNameOfClass(Class<?> type) {
                var names = new ArrayDeque<String>();
                for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
                    names.addFirst(c.getSimpleName());
                }
                String name = names.removeFirst().replaceFirst("(Controller|Service|Issuing)$", "");
                for (String inner : names) {
                    name = join(name, inner);
                }
                return name;
            }
        }) {
        }.openapi31(true);
    }

    /** InvoiceProfile + ProfileView = InvoiceProfileView: o pedaço em comum aparece uma vez só. */
    private static String join(String outer, String inner) {
        if (inner.contains(outer)) {
            return inner;
        }
        for (int i = 1; i < outer.length(); i++) {
            if (Character.isUpperCase(outer.charAt(i)) && inner.startsWith(outer.substring(i))) {
                return outer.substring(0, i) + inner;
            }
        }
        return outer + inner;
    }

    /**
     * Diz o que sempre vem na resposta. Registro de resposta não tem validação: nele todo campo vem,
     * menos os marcados com {@code @Nullable}. No de entrada, valem as anotações de validação.
     */
    @Bean
    ModelConverter requiredFields() {
        return new ModelConverter() {
            @Override
            public @Nullable Schema<?> resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
                Schema<?> resolved = chain.hasNext() ? chain.next().resolve(type, context, chain) : null;
                Class<?> raw = rawClass(type);
                if (resolved == null || raw == null || !raw.isRecord() || !raw.getName().startsWith("dev.azbito.razao")) {
                    return resolved;
                }
                Schema<?> target = resolved.get$ref() == null ? resolved
                    : context.getDefinedModels().get(resolved.get$ref().substring("#/components/schemas/".length()));
                if (target != null && target.getProperties() != null) {
                    markRequired(raw, target);
                }
                return resolved;
            }
        };
    }

    private static @Nullable Class<?> rawClass(AnnotatedType type) {
        return switch (type.getType()) {
            case Class<?> c -> c;
            case JavaType j -> j.getRawClass();
            case java.lang.reflect.ParameterizedType p when p.getRawType() instanceof Class<?> c -> c;
            case null, default -> null;
        };
    }

    private static void markRequired(Class<?> type, Schema<?> schema) {
        var required = new TreeSet<String>();
        collectRequired(type, required);
        required.retainAll(schema.getProperties().keySet());
        schema.setRequired(List.copyOf(required));
    }

    private static void collectRequired(Class<?> type, Set<String> required) {
        RecordComponent[] components = type.getRecordComponents();
        boolean validated = Arrays.stream(components).anyMatch(c -> hasConstraint(c, Set.of()));
        for (RecordComponent c : components) {
            if (c.getAccessor().isAnnotationPresent(JsonUnwrapped.class)) {
                collectRequired(c.getType(), required);
            } else if (c.getType().isPrimitive()
                || (validated ? hasConstraint(c, Set.of("NotNull", "NotBlank", "NotEmpty")) : !isNullable(c))) {
                required.add(c.getName());
            }
        }
    }

    /** @param names só estas anotações contam; vazio, qualquer uma de validação */
    private static boolean hasConstraint(RecordComponent component, Set<String> names) {
        return Arrays.stream(component.getAccessor().getAnnotations()).map(Annotation::annotationType)
            .anyMatch(a -> a.getPackageName().startsWith("jakarta.validation")
                && (names.isEmpty() || names.contains(a.getSimpleName())));
    }

    private static boolean isNullable(RecordComponent component) {
        return component.getAnnotatedType().isAnnotationPresent(Nullable.class);
    }
}
