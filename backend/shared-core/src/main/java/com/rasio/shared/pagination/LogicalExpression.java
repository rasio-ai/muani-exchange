package com.rasio.shared.pagination;
import javax.persistence.criteria.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Ekspresi logis untuk kondisi kompleks, misalnya kueri OR dengan beberapa nilai untuk satu properti
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 *
 */
public class LogicalExpression implements Criterion {
    private Criterion[] criterion;  // Ekspresi yang termuat dalam ekspresi logis
    private Operator operator;      //Operator

    public LogicalExpression(Criterion[] pageCriteria, Operator operator) {
        this.criterion = pageCriteria;
        this.operator = operator;
    }

    @Override
    public Predicate toPredicate(Root<?> root, CriteriaQuery<?> query,
                                 CriteriaBuilder builder) {
        List<Predicate> predicates = new ArrayList<Predicate>();
        for(int i = 0; i<this.criterion.length; i++){
            predicates.add(this.criterion[i].toPredicate(root, query, builder));
        }
        switch (operator) {
            case OR:
                return builder.or(predicates.toArray(new Predicate[predicates.size()]));
            default:
                return null;
        }
    }

}