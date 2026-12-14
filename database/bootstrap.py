"""Seed one ordinary member into an isolated MySQL install. No default credentials."""
import argparse
from base64 import b64encode
from hashlib import pbkdf2_hmac
import os
from getpass import getpass
from pathlib import Path
import re
import secrets
import subprocess
import sys


def amount(label: str) -> str:
    value = input(f'{label} USDT [10000]: ').strip() or '10000'
    if not re.fullmatch(r'[0-9]{1,8}(?:\.[0-9]{1,8})?', value) or not value.strip('0.'):
        raise SystemExit('Expected a positive amount with up to 8 decimal places.')
    return value


def main() -> None:
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('mysql', type=Path, help='mysql client executable')
    args.add_argument('--port', type=int, required=True, help='port of the new local MySQL instance')
    args.add_argument('--database', required=True)
    args.add_argument('--user', default='root', help='operator of the new local DB')
    cfg = args.parse_args()
    if not cfg.mysql.is_file() or not (1024 <= cfg.port <= 65535) or cfg.port == 3306:
        args.error('Use an explicit mysql executable and an isolated port other than 3306.')
    if not re.fullmatch(r'muani(?:_[a-z0-9_]{1,36})?', cfg.database, re.ASCII):
        args.error('Choose a new database named muani or muani_<suffix>.')
    if not sys.stdin.isatty():
        args.error('Run interactively. Do not pipe credentials.')
    email = input('Email akun baru [demo@muani.test]: ').strip() or 'demo@muani.test'
    if not re.fullmatch(r'[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}', email) or len(email) > 190:
        args.error('Invalid email.')
    spot, futures = amount('Spot'), amount('Futures')
    password = getpass('Password akun baru (kosong = buat acak): ')
    generated = not password
    if generated:
        password = secrets.token_urlsafe(24)
    elif password != getpass('Ulangi password: '):
        args.error('Passwords do not match.')
    encoded = password.encode('utf-8')
    if not (16 <= len(encoded) <= 64):
        args.error('Password must be 16 to 64 UTF-8 bytes.')
    salt = secrets.token_bytes(16)
    digest = pbkdf2_hmac('sha256', encoded, salt, 600_000)
    hashed = 'pbkdf2-sha256$600000$' + b64encode(salt).decode('ascii') + '$' + b64encode(digest).decode('ascii')
    sql = (Path(__file__).resolve().parent / '03-bootstrap-account.mysql57.sql').read_text(encoding='utf-8')
    variables = (f"SET @muani_email=CONVERT(0x{email.encode('ascii').hex()} USING utf8mb4), "
                 f"@muani_password_hash='{hashed}', @muani_spot_usdt={spot}, @muani_futures_usdt={futures};\n")
    # mysql gets the SQL on stdin, so do not let its password prompt read that pipe.
    # This transient environment is only passed to the one local mysql child process.
    env = os.environ.copy()
    env['MYSQL_PWD'] = getpass('Password operator MySQL instalasi ini: ')
    try:
        result = subprocess.run([str(cfg.mysql.resolve()), '--no-defaults', '--skip-auto-rehash', '--protocol=TCP',
                                 '--host=127.0.0.1', f'--port={cfg.port}', f'--user={cfg.user}',
                                 '--default-character-set=utf8mb4', '--batch', '--binary-mode', '--connect-timeout=8',
                                 f'--database={cfg.database}'], input=(variables + sql).encode('utf-8'),
                                env=env, capture_output=True, timeout=30)
    except (OSError, subprocess.TimeoutExpired):
        raise SystemExit('Bootstrap did not finish. Verify the database before retrying.') from None
    finally:
        del env['MYSQL_PWD']
    if result.returncode:
        # mysql can echo failing SQL. Do not replay stderr containing credentials.
        raise SystemExit('Bootstrap rejected. Check the isolated database, privileges and one-time seed status; no password output.')
    print(f'Akun anggota baru: {email}\nSpot: {spot} USDT · Futures: {futures} USDT')
    if generated:
        print(f'Password baru (simpan secara privat): {password}')


if __name__ == '__main__':
    main()
