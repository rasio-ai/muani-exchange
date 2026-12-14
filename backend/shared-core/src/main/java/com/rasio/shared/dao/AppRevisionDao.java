package com.rasio.shared.dao;

import com.rasio.shared.constant.Platform;
import com.rasio.shared.dao.base.BaseDao;
import com.rasio.shared.entity.AppRevision;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Title: ${file_name}
 * @Description:
 * @date 2019/4/2416:18
 */
public interface AppRevisionDao extends BaseDao<AppRevision> {
    AppRevision findAppRevisionByPlatformOrderByIdDesc(Platform platform);
}
