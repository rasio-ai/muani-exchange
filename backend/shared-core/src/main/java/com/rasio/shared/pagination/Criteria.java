package com.rasio.shared.pagination;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import javax.persistence.criteria.*;
/**
 * Definisikan wadah untuk kriteria kueri
 * @param <T>
 */
public class Criteria<T> implements Specification<T> {
    private List<Criterion> criteria = new ArrayList<Criterion>();

    @Override
    public Predicate toPredicate(Root<T> root, CriteriaQuery<?> query, CriteriaBuilder builder) {
        if (!criteria.isEmpty()) {
            List<Predicate> predicates = new ArrayList<Predicate>();
            for(Criterion c : criteria){
                predicates.add(c.toPredicate(root, query,builder));
            }
            // Gabungkan semua kriteria dengan and
            if (predicates.size() > 0) {
                return builder.and(predicates.toArray(new Predicate[predicates.size()]));
            }
        }
        return builder.conjunction();
    }
    /**
     * Tambahkan ekspresi kondisi sederhana
     */
    public void add(Criterion criterion){
        if(criterion !=null){
            criteria.add(criterion);
        }
    }

    /**
     * Pengurutan
     * QueryBuilderUtils.sort("name","id.desc"); berarti mengurutkan berdasarkan name secara menaik, lalu berdasarkan xh secara menurun
     */
    public  Sort sort(String... fields) {
        List<Sort.Order> orders = new ArrayList<Sort.Order>();
        for(String f:fields) {
            orders.add(generateOrderStatic(f));
        }
        return new Sort(orders);
    }

    public static Sort sortStatic(String... fields) {
        List<Sort.Order> orders = new ArrayList<Sort.Order>();
        for(String f:fields) {
            orders.add(generateOrderStatic(f));
        }
        return new Sort(orders);
    }

    private static Sort.Order generateOrderStatic(String f) {
        Sort.Order order = null;
        String[] ff = f.split("\\.");
        if(ff.length>1) {
            if("desc".equals(ff[1])) {
                order = new Sort.Order(Sort.Direction.DESC,ff[0]);
            } else {
                order = new Sort.Order(Sort.Direction.ASC,ff[0]);
            }
            return order;
        }
        order = new Sort.Order(f);
        return order;
    }


}