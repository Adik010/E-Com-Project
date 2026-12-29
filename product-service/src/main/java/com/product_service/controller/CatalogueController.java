package com.product_service.controller;

import com.product_service.dto.APIResponseDto;
import com.product_service.entity.ProductVariant;
import com.product_service.entity.SubCategory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/product")
public class CatalogueController {
    private final EntityManager em;
    public CatalogueController(EntityManager em) { this.em = em; }
    public record Subcategory(Integer id, String name) {}
    public record Item(Long variantId, Integer productId, String product, String brand,
                       String sku, BigDecimal price, Integer stock, String currency,
                       String manufacturerReference, String color, String processor,
                       String ram, String storage, Integer categoryId) {
        public Item(Long variantId, Integer productId, String product, String brand,
                    String sku, BigDecimal price, Integer stock, String currency) {
            this(variantId, productId, product, brand, sku, price, stock, currency,
                    null, null, null, null, null, null);
        }
    }
    public record Results(List<Item> items, int page, int size, boolean hasNext) {}

    @GetMapping("/list/categories/{id}/subcategories")
    @Transactional(readOnly = true)
    public APIResponseDto<List<Subcategory>> subcategories(@PathVariable Integer id) {
        if (em.find(com.product_service.entity.Category.class, id) == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found");
        var rows = em.createQuery("select s from SubCategory s where s.category.id = :id order by s.id", SubCategory.class)
                .setParameter("id", id).getResultList();
        return new APIResponseDto<>("Subcategories retrieved", 200,
                rows.stream().map(s -> new Subcategory(s.getId(), s.getName())).toList());
    }

    @GetMapping("/catalogue")
    @Transactional(readOnly = true)
    public APIResponseDto<Results> catalogue(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "false") boolean inStock,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE
                || (minPrice != null && minPrice.signum() < 0)
                || (maxPrice != null && maxPrice.signum() < 0)
                || (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid filters or pagination");
        var cb = em.getCriteriaBuilder();
        var query = cb.createQuery(Item.class);
        var v = query.from(ProductVariant.class);
        var b = v.join("brand");
        var p = b.join("products");
        var sub = p.join("subCategory", jakarta.persistence.criteria.JoinType.LEFT);
        List<Predicate> filters = new ArrayList<>();
        filters.add(cb.isTrue(v.get("active")));
        if (!keyword.isBlank()) {
            String term = "%" + keyword.strip().toLowerCase(java.util.Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            filters.add(cb.or(cb.like(cb.lower(p.get("name")), term, '!'),
                    cb.like(cb.lower(b.get("name")), term, '!'),
                    cb.like(cb.lower(sub.get("name")), term, '!'),
                    cb.like(cb.lower(v.get("manufacturerReference")), term, '!'),
                    cb.like(cb.lower(v.get("sku")), term, '!')));
        }
        if (categoryId != null) filters.add(cb.equal(sub.get("category").get("id"), categoryId));
        if (brand != null && !brand.isBlank()) filters.add(cb.equal(cb.lower(b.get("name")), brand.strip().toLowerCase(java.util.Locale.ROOT)));
        if (minPrice != null) filters.add(cb.ge(v.get("price"), minPrice));
        if (maxPrice != null) filters.add(cb.le(v.get("price"), maxPrice));
        if (inStock) filters.add(cb.gt(v.get("quantity"), 0));
        query.select(cb.construct(Item.class, v.get("id"), p.get("id"), p.get("name"),
                b.get("name"), v.get("sku"), v.get("price"), v.get("quantity"), cb.literal("DZD"),
                v.get("manufacturerReference"), v.get("color"), v.get("processor"), v.get("ram"),
                v.get("storage"), sub.get("category").get("id")))
                .where(filters.toArray(Predicate[]::new)).orderBy(cb.asc(v.get("id")));
        var rows = em.createQuery(query).setFirstResult(page * size).setMaxResults(size + 1).getResultList();
        var items = rows.stream().limit(size).toList();
        return new APIResponseDto<>("Catalogue retrieved", 200, new Results(items, page, size, rows.size() > size));
    }
}
