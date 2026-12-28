package dev.azbito.razao.platform.web;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/** Página de uma lista. {@code page} começa em 0. */
public record PageOf<T>(List<T> items, int page, int size, long total) {

    public static final int DEFAULT_SIZE = 50;

    public static <E, T> PageOf<T> of(Page<E> page, Function<E, T> view) {
        return new PageOf<>(page.getContent().stream().map(view).toList(), page.getNumber(), page.getSize(), page.getTotalElements());
    }

    /** Texto digitado na busca, pronto para {@code like}: sem curingas do usuário. */
    public static String like(String search) {
        String text = search == null ? "" : search.strip().toLowerCase();
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
