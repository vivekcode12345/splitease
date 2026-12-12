package com.splitease.expense;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public class ExpenseSearchRepositoryImpl implements ExpenseSearchRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Long> searchIds(Long groupId, ExpenseFilters filters, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> idQuery = cb.createQuery(Long.class);
        Root<Expense> expense = idQuery.from(Expense.class);
        idQuery.select(expense.get("id"));
        idQuery.where(predicates(cb, expense, groupId, filters).toArray(Predicate[]::new));
        List<jakarta.persistence.criteria.Order> orders = new ArrayList<>();
        pageable.getSort().forEach(order -> orders.add(order.isAscending()
                ? cb.asc(expense.get(order.getProperty()))
                : cb.desc(expense.get(order.getProperty()))));
        orders.add(cb.desc(expense.get("id")));
        idQuery.orderBy(orders);
        TypedQuery<Long> query = entityManager.createQuery(idQuery);
        query.setFirstResult(Math.toIntExact(pageable.getOffset()));
        query.setMaxResults(pageable.getPageSize());

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Expense> countRoot = countQuery.from(Expense.class);
        countQuery.select(cb.count(countRoot));
        countQuery.where(predicates(cb, countRoot, groupId, filters).toArray(Predicate[]::new));
        long total = entityManager.createQuery(countQuery).getSingleResult();
        List<Long> ids = query.getResultList();
        return new PageImpl<>(ids, pageable, total);
    }

    @Override
    public List<Expense> findPageWithDetails(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return entityManager.createQuery("""
                SELECT DISTINCT e FROM Expense e
                JOIN FETCH e.paidBy
                JOIN FETCH e.createdBy
                LEFT JOIN FETCH e.updatedBy
                LEFT JOIN FETCH e.splits s
                LEFT JOIN FETCH s.user
                WHERE e.id IN :ids
                """, Expense.class)
                .setParameter("ids", ids)
                .getResultList();
    }

    private List<Predicate> predicates(
            CriteriaBuilder cb,
            Root<Expense> expense,
            Long groupId,
            ExpenseFilters filters) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(expense.get("group").get("id"), groupId));
        if (filters.q() != null) {
            String query = escapeLike(filters.q().toLowerCase(Locale.ROOT));
            predicates.add(cb.like(cb.lower(expense.get("description")), "%" + query + "%", '\\'));
        }
        if (filters.category() != null) {
            predicates.add(cb.equal(cb.lower(expense.get("category")),
                    filters.category().toLowerCase(Locale.ROOT)));
        }
        if (filters.paidBy() != null) {
            predicates.add(cb.equal(expense.get("paidBy").get("id"), filters.paidBy()));
        }
        if (filters.from() != null) {
            predicates.add(cb.greaterThanOrEqualTo(expense.get("createdAt"),
                    filters.from().atStartOfDay().toInstant(ZoneOffset.UTC)));
        }
        if (filters.to() != null) {
            LocalDate dayAfter = filters.to().plusDays(1);
            predicates.add(cb.lessThan(expense.get("createdAt"),
                    dayAfter.atStartOfDay().toInstant(ZoneOffset.UTC)));
        }
        if (filters.minAmount() != null) {
            predicates.add(cb.greaterThanOrEqualTo(expense.get("totalAmount"), filters.minAmount()));
        }
        if (filters.maxAmount() != null) {
            predicates.add(cb.lessThanOrEqualTo(expense.get("totalAmount"), filters.maxAmount()));
        }
        return predicates;
    }

    private String escapeLike(String query) {
        return query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
