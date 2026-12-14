-- New instrument definitions only. Run once, after 01-schema.mysql57.sql on a fresh DB.
-- No synthetic prices, trades, candles, ads or orders. Fees/lot sizes are example configuration.
START TRANSACTION;

INSERT INTO country (zh_name, area_code, en_name, language, local_currency, sort)
VALUES ('Indonesia', '62', 'Indonesia', 'id_ID', 'IDR', 1);

INSERT INTO coin (id, name, name_cn, unit, status, sort, usd_rate, cny_rate, min_tx_fee, max_tx_fee,
                  enable_rpc, can_auto_withdraw, can_withdraw, can_recharge, can_transfer, is_platform_coin)
VALUES (1,'USDT','USDT','USDT',0,1,0,0,0,0,0,0,0,0,1,0),
       (2,'BTC','BTC','BTC',0,2,0,0,0,0,0,0,0,0,1,0),
       (3,'ETH','ETH','ETH',0,3,0,0,0,0,0,0,0,0,1,0),
       (4,'LTC','LTC','LTC',0,4,0,0,0,0,0,0,0,0,1,0),
       (5,'SOL','SOL','SOL',0,5,0,0,0,0,0,0,0,0,1,0);

INSERT INTO exchange_coin (symbol, base_symbol, coin_symbol, base_coin_scale, coin_scale, enable,
                           sort, fee, min_turnover, min_volume, max_volume, min_sell_price, max_buy_price)
VALUES ('BTC/USDT','USDT','BTC',2,6,1,1,0.0010,1,0.000001,100,0,0),
       ('ETH/USDT','USDT','ETH',2,6,1,2,0.0010,1,0.000001,1000,0,0),
       ('LTC/USDT','USDT','LTC',2,5,1,3,0.0010,1,0.00001,10000,0,0),
       ('SOL/USDT','USDT','SOL',3,5,1,4,0.0010,1,0.00001,10000,0,0);

INSERT INTO contract_coin (id, symbol, name, base_symbol, coin_symbol, base_coin_scale, coin_scale,
                           sort, type, enable, visible, exchangeable, share_number, leverage)
VALUES (1,'BTC/USDT','BTC perpetual','USDT','BTC',2,6,1,0,1,1,1,0.001,'5,10,20'),
       (2,'ETH/USDT','ETH perpetual','USDT','ETH',2,6,2,0,1,1,1,0.01,'5,10,20'),
       (3,'LTC/USDT','LTC perpetual','USDT','LTC',2,5,3,0,1,1,1,0.1,'5,10,20'),
       (4,'SOL/USDT','SOL perpetual','USDT','SOL',3,5,4,0,1,1,1,0.1,'5,10,20'),
       (5,'XAU/USDT','Gold reference','USDT','XAU',2,6,5,0,1,1,0,0.001,'1'),
       (6,'XAG/USDT','Silver reference','USDT','XAG',2,6,6,0,1,1,0,0.01,'1'),
       (7,'EUR/USDT','EUR/USD reference','USDT','EUR',5,6,7,0,1,1,0,1,'1'),
       (8,'GBP/USDT','GBP/USD reference','USDT','GBP',5,6,8,0,1,1,0,1,'1'),
       (9,'JPY/USDT','USD/JPY reference','USDT','JPY',3,6,9,0,1,1,0,0.01,'1');

INSERT INTO otc_coin (id, name, name_cn, unit, sort, status, is_platform_coin,
                      buy_min_amount, sell_min_amount, jy_rate)
VALUES (1,'USDT','USDT','USDT',1,0,0,1,1,0);

-- An initialized empty pool, not a balance migration. IDs refer only to the new listings above.
INSERT INTO futures_usdt_cutover (id, applied_at, btc_id, eth_id, ltc_id, sol_id)
VALUES (1, UTC_TIMESTAMP(), 1, 2, 3, 4);

COMMIT;
