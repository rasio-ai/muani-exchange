package com.rasio.swap.core.service;

import com.rasio.shared.entity.Order;
import com.rasio.shared.service.LocaleMessageSourceService;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractOrderEntrust;
import com.rasio.swap.core.entity.ContractOrderEntrustStatus;
import com.rasio.swap.core.entity.ContractOrderEntrustType;
import com.rasio.swap.core.entity.ContractOrderPattern;

import com.rasio.swap.core.dao.ContractOrderEntrustRepository;

import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.Restrictions;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class ContractOrderEntrustService  extends BaseService {
    @Autowired
    private LocaleMessageSourceService msService;

    @Autowired
    private ContractOrderEntrustRepository contractOrderEntrustRepository;

    public Page<ContractOrderEntrust> findAll(Predicate predicate, Pageable pageable) {
        return contractOrderEntrustRepository.findAll(predicate, pageable);
    }
    public ContractOrderEntrust save(ContractOrderEntrust order) {
        return contractOrderEntrustRepository.saveAndFlush(order);
    }
    /**
     * Cari semua order yang perlu diproses
     * @return
     */
    public List<ContractOrderEntrust> findAllNeedMatch() {
        return contractOrderEntrustRepository.findAllNeedMatch();
    }

    /**
     * Cari order aktif milik pengguna tertentu untuk aset tertentu (termasuk order pembukaan dan penutupan posisi)
     * @param memberId
     * @param pattern
     * @return
     */
    public long queryEntrustingOrdersCountByContractCoinIdAndPattern(Long memberId, Long contractCoinId, ContractOrderPattern pattern) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("contractId", contractCoinId, false));
        specification.add(Restrictions.eq("patterns", pattern, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));

        return contractOrderEntrustRepository.count(specification);
    }

    /**
     * Cari order aktif milik pengguna tertentu untuk aset tertentu (termasuk order pembukaan dan penutupan posisi)
     * @param memberId
     * @param contractCoinId
     * @return
     */
    public long queryEntrustingOrdersCountByContractCoinId(Long memberId, Long contractCoinId) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("contractId", contractCoinId, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));

        return contractOrderEntrustRepository.count(specification);
    }

    /**
     * Cari order pembukaan posisi yang aktif pada mode posisi tertentu (hanya order pembukaan posisi), untuk aset tertentu
     * @param memberId
     * @return
     */
    public List<ContractOrderEntrust> queryEntrustOpeningOrdersBySymbol(Long memberId, Long contractCoinId) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("contractId", contractCoinId, false));
        specification.add(Restrictions.eq("entrustType", ContractOrderEntrustType.OPEN, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));
        return contractOrderEntrustRepository.findAll(specification);
    }

    /**
     * Cari order penutupan posisi yang aktif pada mode posisi tertentu (hanya order penutupan posisi), untuk aset tertentu
     * @param memberId
     * @return
     */
    public List<ContractOrderEntrust> queryEntrustClosingOrdersBySymbolAndDirection(Long memberId, String symbol, ContractOrderDirection direction) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("direction", direction, false));
        specification.add(Restrictions.eq("entrustType", ContractOrderEntrustType.CLOSE, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));
        return contractOrderEntrustRepository.findAll(specification);
    }

    /**
     * Cari semua order pembukaan posisi yang aktif
     * @param memberId
     * @return
     */
    public List<ContractOrderEntrust> queryAllEntrustOpeningOrders(Long memberId) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("entrustType", ContractOrderEntrustType.OPEN, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));
        return contractOrderEntrustRepository.findAll(specification);
    }
    /**
     * Cari semua order penutupan posisi yang aktif berdasarkan ID kontrak
     * @param memberId
     * @return
     */
    public List<ContractOrderEntrust> queryAllEntrustClosingOrdersByContractCoin(Long memberId, Long contractId, ContractOrderDirection direction) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("contractId", contractId, false));
        specification.add(Restrictions.eq("direction", direction, false));
        specification.add(Restrictions.eq("entrustType", ContractOrderEntrustType.CLOSE, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));
        return contractOrderEntrustRepository.findAll(specification);
    }
    /**
     * Cari semua order pembukaan posisi yang aktif untuk pengguna dan aset tertentu
     * @param memberId
     * @param symbol
     * @return
     */
    public List<ContractOrderEntrust> queryAllEntrustOpeningOrdersBySymbol(Long memberId, String symbol) {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();

        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("symbol", symbol, false));
        specification.add(Restrictions.eq("entrustType", ContractOrderEntrustType.OPEN, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));
        return contractOrderEntrustRepository.findAll(specification);
    }

    /**
     * Cari semua order pembukaan posisi yang aktif untuk pengguna dan aset tertentu (dengan paginasi)
     * @param memberId
     * @param contractCoinId
     * @return
     */
    public Page<ContractOrderEntrust> queryPageEntrustingOrdersBySymbol(Long memberId, Long contractCoinId, int pageNo, int pageSize) {

        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "createTime"));
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();

        PageRequest pageRequest = new PageRequest(pageNo - 1, pageSize, orders);

        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("contractId", contractCoinId, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_ING, false));

        return contractOrderEntrustRepository.findAll(specification, pageRequest);
    }

    /**
     * Cari seluruh riwayat order pengguna untuk aset tertentu (dengan paginasi)
     * @param memberId
     * @return
     */
    public Page<ContractOrderEntrust> queryPageEntrustHistoryOrdersBySymbol(Long memberId, Long contractCoinId, int pageNo, int pageSize) {

        Sort orders = new Sort(new Sort.Order(Sort.Direction.DESC, "createTime"));
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();

        PageRequest pageRequest = new PageRequest(pageNo - 1, pageSize, orders);

        specification.add(Restrictions.eq("memberId", memberId, false));
        specification.add(Restrictions.eq("contractId", contractCoinId, false));
        specification.add(Restrictions.ne("status", ContractOrderEntrustStatus.ENTRUST_ING, false));

        return contractOrderEntrustRepository.findAll(specification, pageRequest);
    }

    public ContractOrderEntrust findOne(Long entrustId) {
        return contractOrderEntrustRepository.findOne(entrustId);
    }

    public void updateStatus(Long id, ContractOrderEntrustStatus status) {
        contractOrderEntrustRepository.updateStatus(id, status);
    }

    public List<ContractOrderEntrust> loadUnMatchOrders(Long id) {
        return contractOrderEntrustRepository.loadUnMatchOrders(id);
    }

    public List<ContractOrderEntrust> findAllByMemberIdAndContractId(long memberId, Long contractCoinId) {
        return contractOrderEntrustRepository.findAllByMemberIdAndContractId(memberId, contractCoinId);
    }

    /**
     * Cari order yang memenuhi syarat pengembalian komisi
     * @return
     */
    public List<ContractOrderEntrust> findCanRewardOrders() {
        Criteria<ContractOrderEntrust> specification = new Criteria<ContractOrderEntrust>();
        specification.add(Restrictions.eq("isReward", 0, false));
        specification.add(Restrictions.eq("status", ContractOrderEntrustStatus.ENTRUST_SUCCESS, false));
        return contractOrderEntrustRepository.findAll(specification);
    }
}
