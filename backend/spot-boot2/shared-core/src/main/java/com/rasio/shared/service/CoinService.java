package com.rasio.shared.service;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.PageModel;
import com.rasio.shared.dao.CoinDao;
import com.rasio.shared.dao.OtcCoinDao;
import com.rasio.shared.dto.CoinDTO;
import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.entity.QCoin;
import com.rasio.shared.pagination.Criteria;
import com.rasio.shared.pagination.PageResult;
import com.rasio.shared.service.Base.BaseService;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.rasio.shared.constant.BooleanEnum.IS_FALSE;
import static com.rasio.shared.constant.BooleanEnum.IS_TRUE;

import java.util.List;
import java.util.stream.Collectors;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/12/29 14:50
 */
@Service
public class CoinService extends BaseService {
    @Autowired
    private CoinDao coinDao;
    @Autowired
    private OtcCoinDao otcCoinDao;

    /**
     * Objek kriteria kueri; paginasi diterapkan jika pageNo dan pageSize sama-sama disertakan
     *
     * @param booleanExpressionList
     * @param pageNo
     * @param pageSize
     * @return
     */
    @Transactional(readOnly = true)
    public PageResult<Coin> query(List<BooleanExpression> booleanExpressionList, Integer pageNo, Integer pageSize) {
        List<Coin> list;
        JPAQuery<Coin> jpaQuery = queryFactory.selectFrom(QCoin.coin);
        if (booleanExpressionList != null) {
            jpaQuery.where(booleanExpressionList.toArray(new BooleanExpression[booleanExpressionList.size()]));
        }
        if (pageNo != null && pageSize != null) {
            list = jpaQuery.offset((pageNo - 1) * pageSize).limit(pageSize).fetch();
        } else {
            list = jpaQuery.fetch();
        }
        return new PageResult<>(list, jpaQuery.fetchCount());//Sertakan jumlah total entri
    }

    public Coin findOne(String name) {
        return coinDao.findById(name).orElse(null);
    }

    public Coin findByUnit(String unit) {
        return coinDao.findByUnit(unit);
    }

    public Coin save(Coin coin) {
        return coinDao.save(coin);
    }

    @Override
    public List<Coin> findAll() {
        return coinDao.findAll();
    }

    public List<Coin> findAllCoinByOtc() {
        List<String> supportUnits = otcCoinDao.findAll().stream().map(x -> x.getUnit()).collect(Collectors.toList());
        if (supportUnits.size() > 0) {
            return coinDao.findAllByOtc(supportUnits);
        } else {
            return null;
        }
    }

    public Page<Coin> pageQuery(Integer pageNo, Integer pageSize) {
        //Cara pengurutan (untuk urutan menurun, gunakan Criteria.sort("id","createTime.desc") ) //Parameter berupa nama field pada kelas entitas
        Sort orders = Criteria.sortStatic("sort");
        //Parameter paginasi
        PageRequest pageRequest = PageRequest.of(pageNo, pageSize, orders);
        //Kriteria kueri
        Criteria<Coin> specification = new Criteria<Coin>();
        return coinDao.findAll(specification, pageRequest);
    }

    public List<Coin> findAllCanWithDraw() {
        return coinDao.findAllByCanWithdrawAndStatusAndHasLegal(IS_TRUE, CommonStatus.NORMAL, false);
    }

    public List<Coin> findAllStatus() {
        return coinDao.findAllByStatusAndHasLegal(CommonStatus.NORMAL, false);
    }


    public void deleteOne(String name) {
        coinDao.deleteById(name);
    }

    /**
     * Tetapkan koin platform
     *
     * @param coin
     */
    @Transactional(rollbackFor = Exception.class)
    public void setPlatformCoin(Coin coin) {
        List<Coin> list = coinDao.findAll();
        list.stream().filter(x ->
                !x.getName().equals(coin.getName())
        ).forEach(x -> {
            x.setIsPlatformCoin(BooleanEnum.IS_FALSE);
            coinDao.save(x);
        });
        coin.setIsPlatformCoin(IS_TRUE);
        coinDao.saveAndFlush(coin);
        OtcCoin otcCoin = otcCoinDao.findOtcCoinByUnit(coin.getUnit());
        if (otcCoin != null) {
            otcCoin.setIsPlatformCoin(IS_TRUE);
            otcCoinDao.saveAndFlush(otcCoin);
        }
        List<OtcCoin> list1 = otcCoinDao.findAll();
        list1.stream().filter(x ->
                !x.getUnit().equals(coin.getUnit())
        ).forEach(x -> {
            x.setIsPlatformCoin(BooleanEnum.IS_FALSE);
            otcCoinDao.save(x);
        });
    }

    public Coin queryPlatformCoin() {
        return coinDao.findCoinByIsPlatformCoin(IS_TRUE);
    }

    /**
     * @Description: Ambil semua jenis aset yang valid
     * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
     */
    public List<Coin> findLegalAll() {
        return (List<Coin>) coinDao.findAll(QCoin.coin.hasLegal.eq(true));
    }

    public Page<Coin> findAll(Predicate predicate, Pageable pageable) {
        return coinDao.findAll(predicate, pageable);
    }

    public Page findLegalCoinPage(PageModel pageModel) {
        BooleanExpression eq = QCoin.coin.hasLegal.eq(true);
        return coinDao.findAll(eq, pageModel.getPageable());
    }

    public List<String> getAllCoinName() {
        List<String> list = coinDao.findAllName();
        return list;
    }

    public List<CoinDTO> getAllCoinNameAndUnit() {
        List<CoinDTO> allNameAndUnit = coinDao.findAllNameAndUnit();
        return allNameAndUnit;
    }

    public List<String> getAllCoinNameLegal() {
        return coinDao.findAllCoinNameLegal();
    }

    public List<String> findAllRpcUnit() {
        return coinDao.findAllRpcUnit();
    }

    /**
     * Tetapkan koin platform
     *
     * @param coin Jenis aset yang akan ditetapkan (dalam keadaan persisten)
     */
    @Transactional(rollbackFor = Exception.class)
    public void setPlatform(Coin coin) {
        //Cabut penetapan koin platform dari aset lain
        List<Coin> coins = coinDao.findAllByIsPlatformCoin(IS_TRUE);
        coins.forEach(x -> x.setIsPlatformCoin(IS_FALSE));
        //Tetapkan aset yang diteruskan sebagai koin platform
        coin.setIsPlatformCoin(IS_TRUE);
    }

}
