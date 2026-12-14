#!/usr/bin/env python3
"""Offline check for the key=value runtime overlays."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent
SERVICES = {
    'service-registry': (37000, None, 'muani-oss-registry', None),
    'account-api': (26001, '/uc', 'muani-oss-account', None),
    'spot-market-service': (26002, '/market', 'bitrade-market', 'muani-oss-market'),
    'spot-trading-api': (26003, '/exchange', 'muani-oss-spot-api', None),
    'spot-matching-engine': (26004, None, 'service-exchange-trade', 'muani-oss-spot-matcher'),
    'swap-trading-service': (26005, '/swap', 'muani-oss-swap', 'muani-oss-swap'),
    'otc-api': (26006, '/otc', 'muani-oss-otc', None),
}


def load(name):
    props = {}
    for line in (ROOT / f'{name}.properties').read_text(encoding='ascii').splitlines():
        if line and not line.startswith('#'):
            key, sep, value = line.partition('=')
            assert sep and key not in props, f'{name}: bad or duplicate key {key}'
            props[key] = value
    return props


common = load('common')
for name, (port, path, app, group) in SERVICES.items():
    props = {**common, **load(name)}
    assert props['server.address'] == '127.0.0.1', name
    assert props['server.port'] == str(port), name
    assert props.get('server.context-path') == path, name
    assert props['spring.application.name'] == app, name
    assert props.get('spring.kafka.consumer.group.id') == group, name
    assert props['spring.jpa.hibernate.ddl-auto'] == 'none', name
    for key in ('spring.data.mongodb.host', 'spring.redis.host', 'spring.mail.host'):
        assert props[key] == '127.0.0.1', f'{name}: {key}'
    assert props['spring.datasource.url'].startswith('jdbc:mysql://127.0.0.1:'), name
    assert props['spring.kafka.bootstrap-servers'].startswith('127.0.0.1:'), name
    assert props['eureka.client.serviceUrl.defaultZone'] == 'http://127.0.0.1:37000/eureka/', name
    for key, value in props.items():
        if re.search(r'password|secret|privateKey', key):
            assert not value or re.fullmatch(r'\$\{[A-Z_]+}', value), f'{name}: {key}'
        assert 'aqmd' not in key.lower() and 'test-hook' not in key.lower(), f'{name}: {key}'

assert common['spring.datasource.initialize'] == common['spring.data.mongodb.auto-index-creation'] == 'false'
assert common['spring.sql.init.mode'] == 'never'
assert load('spot-market-service')['tm.feed.htx-spot.enabled'] == 'false'
swap = load('swap-trading-service')
assert swap['tm.futures.shared-usdt'] == 'true' and swap['tm.feed.htx-legacy.enabled'] == 'false'
assert swap['tm.feed.tradfi-reference.enabled'] == 'false'
assert all(swap[f'tm.feed.{venue}'] == '' for venue in ('binance', 'bitget', 'htx-swap'))
for key in ('enabled', 'fsync', 'halt-on-wal-error'):
    assert load('spot-matching-engine')[f'engine.durability.{key}'] == 'true'
print('7 runtime overlays: ports, discovery, credential placeholders, schema and safety defaults OK')
