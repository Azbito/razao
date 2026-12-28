package dev.azbito.razao.companies.internal;

import dev.azbito.razao.platform.access.RequiresMember;
import java.util.List;

import dev.azbito.razao.companies.Cities;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Empresas")
@RestController
class CityController {

    private static final int LIMIT = 20;

    /** @param search começo ou parte do nome, com ou sem acento, ou o código do IBGE */
    @Operation(summary = "Procurar município")
    @RequiresMember
    @GetMapping("/api/cities")
    List<Cities.City> search(@RequestParam @Size(min = 2, max = 60) String search) {
        return Cities.search(search, LIMIT);
    }
}
