package com.rasio.shared.dao;

import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.DataDictionary;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Title: ${file_name}
 * @Description:
 * @date 2019/4/1214:15
 */
public interface DataDictionaryDao extends BaseDao<DataDictionary> {
    DataDictionary findByBond(String bond);
}
