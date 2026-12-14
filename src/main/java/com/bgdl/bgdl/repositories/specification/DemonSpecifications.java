package com.bgdl.bgdl.repositories.specification;

import com.bgdl.bgdl.models.entity.Demon;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.jpa.domain.Specification;

public final class DemonSpecifications {
    private DemonSpecifications() {
    }

    public static Specification<Demon> active() {
        return (root, query, criteriaBuilder) -> criteriaBuilder.isNull(root.get("deletedAt"));
    }

    public static Specification<Demon> positionBetween(Integer min, Integer max) {
        return (root, query, cb) -> cb.and(
                min == null ? cb.conjunction() : cb.greaterThanOrEqualTo(root.get("position"), min),
                max == null ? cb.conjunction() : cb.lessThanOrEqualTo(root.get("position"), max));
    }

    public static Specification<Demon> hasAllSkillsetTags(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return (root, query, cb) -> cb.conjunction();
        }
        return (root, query, cb) -> {
            var subquery = query.subquery(Long.class);
            var demon = subquery.from(Demon.class);
            var tag = demon.join("skillsetTags");
            subquery.select(cb.countDistinct(tag.get("id")))
                    .where(cb.equal(demon.get("id"), root.get("id")), tag.get("id").in(ids),
                            cb.isNull(tag.get("deletedAt")));
            return cb.equal(subquery, (long) ids.size());
        };
    }

    public static Specification<Demon> nameContains(String name) {
        if (name == null || name.isBlank()) {
            return (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();
        }

        String normalizedName = "%" + name.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.like(criteriaBuilder.lower(root.get("levelTitle")), normalizedName);
    }

    public static Specification<Demon> hasAnySkillsetTag(Set<UUID> skillsetTagIds) {
        if (skillsetTagIds == null || skillsetTagIds.isEmpty()) {
            return (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();
        }

        Set<UUID> normalizedTagIds = skillsetTagIds.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (normalizedTagIds.isEmpty()) {
            return (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();
        }

        return (root, query, criteriaBuilder) -> {
            query.distinct(true);
            var tag = root.join("skillsetTags");
            return criteriaBuilder.and(tag.get("id").in(normalizedTagIds),
                    criteriaBuilder.isNull(tag.get("deletedAt")));
        };
    }
}
