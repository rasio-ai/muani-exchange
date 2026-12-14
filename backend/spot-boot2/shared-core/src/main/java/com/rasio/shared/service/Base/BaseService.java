package com.rasio.shared.service.Base;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.pagination.PageListMapResult;
import com.rasio.shared.pagination.PageResult;
import com.rasio.shared.pagination.QueryDslContext;
import com.querydsl.core.Tuple;
import com.querydsl.core.types.EntityPath;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.EntityPathBase;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/1/18 10:29
 */
@Component
public class BaseService<T> extends TopBaseService {

    //Factory kueri JPA
    @Autowired
    protected JPAQueryFactory queryFactory;

    /**
     * Ambil daftar
     *
     * @param pageNo             Parameter paginasi
     * @param pageSize           Ukuran halaman
     * @param predicateList      Kriteria kueri
     * @param entityPathBase     Tabel yang dikueri
     * @param orderSpecifierList Kriteria pengurutan
     * @return
     */
    @Transactional(readOnly = true)
    public PageResult<T> queryDsl(Integer pageNo, Integer pageSize, List<Predicate> predicateList, EntityPathBase<T> entityPathBase, List<OrderSpecifier> orderSpecifierList) {
        List<T> list;
        //Tabel yang dikueri
        JPAQuery<T> jpaQuery = queryFactory.selectFrom(entityPathBase);
        //Kriteria kueri
        if (predicateList != null && predicateList.size() > 0) {
            jpaQuery.where(predicateList.toArray(new Predicate[predicateList.size()]));
        }
        //Cara pengurutan
        if (orderSpecifierList != null && orderSpecifierList.size() > 0) {
            jpaQuery.orderBy(orderSpecifierList.toArray(new OrderSpecifier[orderSpecifierList.size()]));
        }
        //Kueri dengan paginasi
        if (pageNo != null && pageSize != null) {
            list = jpaQuery.offset((pageNo - 1) * pageSize).limit(pageSize).fetch();
        } else {
            list = jpaQuery.fetch();
        }
        return new PageResult<>(list, pageNo, pageSize, jpaQuery.fetchCount());
    }


    /**
     * Ambil satu entri
     *
     * @param predicate      Kriteria kueri
     * @param entityPathBase Tabel yang dikueri
     * @return
     */
    @Transactional(readOnly = true)
    public T queryOneDsl(Predicate predicate, EntityPathBase<T> entityPathBase) {
        return queryFactory.selectFrom(entityPathBase).where(predicate).fetchFirst();
    }

    //Kueri gabungan beberapa tabel

    /**
     * @param expressions        Ambil daftar
     * @param entityPaths        Tabel yang dikueri
     * @param predicates         Kondisi
     * @param orderSpecifierList Pengurutan
     * @param pageNo             Nomor halaman
     * @param pageSize           Ukuran halaman
     */
    @Transactional(readOnly = true)
    public PageListMapResult queryDslForPageListResult(
            List<Expression> expressions,
            List<EntityPath> entityPaths,
            List<Predicate> predicates,
            List<OrderSpecifier> orderSpecifierList,
            Integer pageNo,
            Integer pageSize) {
        JPAQuery<Tuple> jpaQuery = queryFactory.select(expressions.toArray(new Expression[expressions.size()]))
                .from(entityPaths.toArray(new EntityPath[entityPaths.size()]))
                .where(predicates.toArray(new Predicate[predicates.size()]));
        List<Tuple> tuples = jpaQuery.orderBy(orderSpecifierList.toArray(new OrderSpecifier[orderSpecifierList.size()]))
                .offset((pageNo - 1) * pageSize).limit(pageSize)
                .fetch();
        List<Map<String, Object>> list = new LinkedList<>();//Kembalikan hasil
        //Kemas hasil
        for (int i = 0; i < tuples.size(); i++) {
            //Telusuri setiap elemen dalam tuples
            Map<String, Object> map = new LinkedHashMap<>();//Satu entri
            for (Expression expression : expressions) {
                map.put(expression.toString().split(" as ")[1],//Gunakan alias sebagai kunci
                        tuples.get(i).get(expression));//Ambil hasil
            }
            list.add(map);
        }
        PageListMapResult pageListMapResult = new PageListMapResult(list, pageNo, pageSize, jpaQuery.fetchCount());//Kemas hasil dengan informasi paginasi
        return pageListMapResult;
    }

    @Transactional(readOnly = true)
    public PageListMapResult queryDslForPageListResult(QueryDslContext qdc, Integer pageNo, Integer pageSize) {
        JPAQuery<Tuple> jpaQuery = queryFactory.select(qdc.expressionToArray())
                .from(qdc.entityPathToArray())
                .where(qdc.predicatesToArray());
        List<Tuple> tuples = jpaQuery.orderBy(qdc.orderSpecifiersToArray())
                .offset((pageNo - 1) * pageSize).limit(pageSize)
                .fetch();
        List<Map<String, Object>> list = new LinkedList<>();//Kembalikan hasil
        //Kemas hasil
        for (int i = 0; i < tuples.size(); i++) {
            //Telusuri setiap elemen dalam tuples
            Map<String, Object> map = new LinkedHashMap<>();//Satu entri
            for (Expression expression : qdc.getExpressions()) {
                map.put(expression.toString().split(" as ")[1],//Gunakan alias sebagai kunci
                        tuples.get(i).get(expression));//Ambil hasil
            }
            list.add(map);
        }
        PageListMapResult pageListMapResult = new PageListMapResult(list, pageNo, pageSize, jpaQuery.fetchCount());//Kemas hasil dengan informasi paginasi
        return pageListMapResult;
    }
}
