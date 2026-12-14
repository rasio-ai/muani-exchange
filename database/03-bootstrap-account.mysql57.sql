-- Run only by the operator of a fresh local installation, after 01 and 02.
-- Set @muani_email, @muani_password_hash, @muani_spot_usdt and @muani_futures_usdt in this session.
-- Generate the PBKDF2 hash with database/bootstrap.py; the database never needs the plaintext password.
-- This procedure refuses a nonempty member/ledger DB, including repeated bootstrap.
DELIMITER $$
CREATE PROCEDURE muani_bootstrap_account()
SQL SECURITY INVOKER
BEGIN
    DECLARE account_id BIGINT;
    DECLARE account_salt CHAR(32);
    DECLARE birth DATETIME;
    DECLARE issued DECIMAL(26,8);
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET @muani_password_hash = NULL;
        RESIGNAL;
    END;
    IF @@SESSION.foreign_key_checks <> 1 OR
       (FIND_IN_SET('STRICT_TRANS_TABLES', @@SESSION.sql_mode) = 0 AND
        FIND_IN_SET('STRICT_ALL_TABLES', @@SESSION.sql_mode) = 0) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Use strict SQL mode and foreign key checks';
    END IF;
    IF @muani_email IS NULL OR CHAR_LENGTH(@muani_email) NOT BETWEEN 6 AND 190 OR
       @muani_email NOT REGEXP '^[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+[.][A-Za-z]{2,}$' OR
       @muani_password_hash IS NULL OR
       BINARY @muani_password_hash NOT REGEXP '^pbkdf2-sha256[$]600000[$][A-Za-z0-9+/]{22}==[$][A-Za-z0-9+/]{43}=$' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Supply a new email and a valid PBKDF2 password hash';
    END IF;
    IF @muani_spot_usdt IS NULL OR @muani_futures_usdt IS NULL OR
       CAST(@muani_spot_usdt AS CHAR) NOT REGEXP '^[0-9]{1,8}([.][0-9]{1,8})?$' OR
       CAST(@muani_futures_usdt AS CHAR) NOT REGEXP '^[0-9]{1,8}([.][0-9]{1,8})?$' OR
       @muani_spot_usdt <= 0 OR @muani_futures_usdt <= 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Supply positive starting USDT balances, each with up to 8 decimals';
    END IF;

    START TRANSACTION;
    -- Lock the new pool marker for this one-time operation.
    SELECT id INTO @muani_marker FROM futures_usdt_cutover WHERE id = 1 FOR UPDATE;
    IF @muani_marker IS NULL OR EXISTS(SELECT 1 FROM member) OR EXISTS(SELECT 1 FROM member_wallet) OR
       EXISTS(SELECT 1 FROM member_contract_wallet) OR EXISTS(SELECT 1 FROM member_futures_usdt) OR
       EXISTS(SELECT 1 FROM member_transaction) OR EXISTS(SELECT 1 FROM wallet_trans_record) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Bootstrap requires an empty initialized exchange database';
    END IF;
    SET birth = UTC_TIMESTAMP();
    SET account_salt = LOWER(HEX(RANDOM_BYTES(16)));
    SET issued = CAST(@muani_spot_usdt AS DECIMAL(26,8)) + CAST(@muani_futures_usdt AS DECIMAL(26,8));
    INSERT INTO member (username,email,password,salt,member_level,status,registration_time,local,country,
                        appeal_success_times,appeal_times,first_level,second_level,third_level,login_count,
                        transactions,transaction_status,real_name_status,publish_advertise)
    VALUES ('Muani Member',@muani_email,@muani_password_hash,
            account_salt,0,0,birth,'Indonesia','Indonesia',0,0,0,0,0,0,0,1,0,0);
    SET account_id = LAST_INSERT_ID();
    UPDATE member SET promotion_code = CONCAT('MUANI', UPPER(HEX(RANDOM_BYTES(6)))) WHERE id = account_id;
    INSERT INTO member_weight_upper (member_id,first_member_id,rate,create_time)
    VALUES (account_id,account_id,0,birth);
    INSERT INTO member_wallet (coin_id,member_id,balance,frozen_balance,is_lock,to_released,version,address)
    SELECT name,account_id,IF(BINARY unit = 'USDT',CAST(@muani_spot_usdt AS DECIMAL(26,8)),0),0,0,0,0,'' FROM coin;
    -- Keep per-pair cash zero. Margin and PnL use the shared account.
    INSERT INTO member_contract_wallet (member_id,contract_id,usdt_balance,usdt_frozen_balance,
                                        coin_pattern,usdt_pattern,coin_buy_leverage,coin_sell_leverage,
                                        usdt_buy_leverage,usdt_sell_leverage,coin_share_number,usdt_share_number)
    SELECT account_id,id,0,0,1,1,10,10,IF(exchangeable=1,10,1),IF(exchangeable=1,10,1),share_number,share_number FROM contract_coin;
    INSERT INTO member_futures_usdt (member_id,cash_usdt)
    VALUES (account_id,CAST(@muani_futures_usdt AS DECIMAL(26,8)));
    -- Type 10 is the legacy manual-credit ledger entry; no admin account is created.
    INSERT INTO member_transaction (member_id,symbol,amount,fee,create_time,type,discount_fee,real_fee)
    VALUES (account_id,'USDT',issued,0,birth,10,'0','0');
    -- Internal allocation of part of the issuance from Spot to Futures; not a second credit.
    INSERT INTO wallet_trans_record (member_id,unit,amount,source,target,create_time)
    VALUES (account_id,'USDT',CAST(@muani_futures_usdt AS DECIMAL(26,8)),0,1,birth);
    IF (SELECT COUNT(*) FROM member_wallet w JOIN coin c ON c.name=w.coin_id
        WHERE w.member_id=account_id AND BINARY c.unit='USDT' AND w.balance=@muani_spot_usdt) <> 1 OR
       NOT EXISTS(SELECT 1 FROM member_futures_usdt WHERE member_id=account_id AND cash_usdt=@muani_futures_usdt) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Starting balances did not reconcile';
    END IF;
    COMMIT;
    SET @muani_password_hash = NULL;
END$$
DELIMITER ;
SET @muani_marker = NULL;
CALL muani_bootstrap_account();
DROP PROCEDURE muani_bootstrap_account;
SET @muani_email = NULL, @muani_spot_usdt = NULL, @muani_futures_usdt = NULL, @muani_marker = NULL;
