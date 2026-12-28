package dev.azbito.razao.platform.access;

import java.util.Map;

/**
 * O que a pessoa do pedido atual pode fazer.
 *
 * @param role nome da função; nulo para quem espera liberação ou é administrador só pelo Keycloak
 */
public record Access(String role, boolean administrator, boolean allCompanies, Map<Area, Level> permissions) {

    public boolean member() {
        return administrator || role != null;
    }

    public boolean allows(Area area, Level needed) {
        Level granted = permissions.get(area);
        return administrator || (granted != null && granted.compareTo(needed) >= 0);
    }
}
