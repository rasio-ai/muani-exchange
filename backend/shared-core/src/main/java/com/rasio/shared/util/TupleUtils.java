package com.rasio.shared.util;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

public class TupleUtils {
    /**
     * @param tuples      Hasil kueri
     * @param expressions Kolom kueri
     * @return
     */
    public static List<Map<String, Object>> tupleToMap(List<Tuple> tuples, List<Expression> expressions) {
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
        return list;
    }
}
