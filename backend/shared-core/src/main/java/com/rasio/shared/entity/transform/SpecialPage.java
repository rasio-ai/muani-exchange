package com.rasio.shared.entity.transform;

import lombok.Data;

import java.util.List;

/**
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 15 Januari 2020
 */
@Data
public class SpecialPage<E> {

    private List<E> context;
    private int currentPage;
    private int totalPage;
    private int pageNumber;
    private int totalElement;
}
