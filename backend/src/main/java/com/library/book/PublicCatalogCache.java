package com.library.book;

import com.library.book.PublicBookDtos.PublicBookSummaryDto;
import com.library.category.CategoryDtos.PublicCategoryDto;
import com.library.common.api.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@ConditionalOnWebApplication
public class PublicCatalogCache extends OncePerRequestFilter {
    private static final long TTL = Duration.ofSeconds(10).toNanos();
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private final BoundedCache<CatalogKey, ApiResponse<List<PublicBookSummaryDto>>> books = new BoundedCache<>(24);
    private final BoundedCache<String, List<PublicCategoryDto>> categories = new BoundedCache<>(1);

    public ApiResponse<List<PublicBookSummaryDto>> books(
        String query, String category, String sort, String period, int page, int size,
        Supplier<ApiResponse<List<PublicBookSummaryDto>>> loader
    ) {
        if ((query != null && !query.isEmpty()) || (category != null && !category.isEmpty())
            || page != 1 || !Set.of(6, 12).contains(size) || !Set.of("latest", "featured", "views").contains(sort)) {
            return loader.get();
        }
        return books.get(new CatalogKey(sort, period, size), loader);
    }

    public List<PublicCategoryDto> categories(Supplier<List<PublicCategoryDto>> loader) {
        return categories.get("all", () -> List.copyOf(loader.get()));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !WRITE_METHODS.contains(request.getMethod())
            || !(path.startsWith("/api/v1/admin/books") || path.startsWith("/api/v1/admin/categories"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        chain.doFilter(request, response);
        if (response.getStatus() >= 200 && response.getStatus() < 300) {
            books.clear();
            categories.clear();
        }
    }

    private record CatalogKey(String sort, String period, int size) {}

    private static final class BoundedCache<K, V> {
        private final int capacity;
        private final LinkedHashMap<K, Entry<V>> entries = new LinkedHashMap<>();
        private long generation;

        private BoundedCache(int capacity) {
            this.capacity = capacity;
        }

        V get(K key, Supplier<V> loader) {
            long startedGeneration;
            synchronized (this) {
                Entry<V> cached = entries.get(key);
                if (cached != null && System.nanoTime() - cached.storedAt() < TTL) return cached.value();
                startedGeneration = generation;
            }
            V value = loader.get();
            synchronized (this) {
                if (startedGeneration == generation) {
                    entries.put(key, new Entry<>(System.nanoTime(), value));
                    if (entries.size() > capacity) entries.pollFirstEntry();
                }
            }
            return value;
        }

        synchronized void clear() {
            generation++;
            entries.clear();
        }

        private record Entry<V>(long storedAt, V value) {}
    }
}
