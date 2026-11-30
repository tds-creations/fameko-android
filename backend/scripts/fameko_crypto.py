#!/usr/bin/env python3
"""
Fameko Production Database Authenticated Encryption Utility
Maintained Python Cryptography Implementation: AES-256-GCM with PBKDF2-HMAC-SHA256 (600k iterations)
"""

import sys
import os

PBKDF2_ITERATIONS = 600_000
LEGACY_PBKDF2_ITERATIONS = 100_000
SALT_SIZE = 16
NONCE_SIZE = 12
TAG_SIZE = 16
MAGIC_HEADER = b'FAM2'

def get_aes_gcm():
    try:
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC
        from cryptography.hazmat.primitives import hashes
        return AESGCM, PBKDF2HMAC, hashes
    except ImportError:
        import subprocess
        subprocess.check_call([sys.executable, "-m", "pip", "install", "--quiet", "cryptography"])
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC
        from cryptography.hazmat.primitives import hashes
        return AESGCM, PBKDF2HMAC, hashes

def derive_key(passphrase: str, salt: bytes, iterations: int = PBKDF2_ITERATIONS) -> bytes:
    AESGCM, PBKDF2HMAC, hashes = get_aes_gcm()
    kdf = PBKDF2HMAC(
        algorithm=hashes.SHA256(),
        length=32,
        salt=salt,
        iterations=iterations,
    )
    return kdf.derive(passphrase.encode('utf-8'))

def resolve_passphrase(pwd_arg: str = None) -> str:
    if pwd_arg and pwd_arg != "-":
        return pwd_arg
    pwd_env = os.environ.get("BACKUP_ENCRYPTION_KEY", "")
    if pwd_env:
        return pwd_env
    raise ValueError("Passphrase must be provided as process argument or via BACKUP_ENCRYPTION_KEY environment variable")

def encrypt_file(in_path: str, out_path: str, passphrase: str):
    if not passphrase:
        raise ValueError("Passphrase cannot be empty")

    AESGCM, _, _ = get_aes_gcm()

    salt = os.urandom(SALT_SIZE)
    nonce = os.urandom(NONCE_SIZE)
    key = derive_key(passphrase, salt, iterations=PBKDF2_ITERATIONS)

    with open(in_path, 'rb') as f:
        plaintext = f.read()

    # Associated Authenticated Data (AAD): header magic + version
    aad = MAGIC_HEADER

    aesgcm = AESGCM(key)
    # AES-256-GCM encrypt returns ciphertext + 16-byte authentication tag
    ciphertext_and_tag = aesgcm.encrypt(nonce, plaintext, aad)

    # Format: MAGIC(4) + SALT(16) + NONCE(12) + CIPHERTEXT_AND_TAG
    header = aad + salt + nonce

    with open(out_path, 'wb') as f:
        f.write(header)
        f.write(ciphertext_and_tag)

def decrypt_file(in_path: str, out_path: str, passphrase: str):
    if not passphrase:
        raise ValueError("Passphrase cannot be empty")

    AESGCM, _, _ = get_aes_gcm()

    with open(in_path, 'rb') as f:
        data = f.read()

    header_len = len(MAGIC_HEADER) + SALT_SIZE + NONCE_SIZE
    if len(data) < header_len + TAG_SIZE:
        raise ValueError("File too short to contain valid Fameko backup header and authentication tag")

    magic = data[:4]
    if magic != MAGIC_HEADER:
        raise ValueError("Invalid Fameko backup header magic (expected FAM2)")

    salt = data[4:20]
    nonce = data[20:32]
    ciphertext_and_tag = data[32:]
    aad = MAGIC_HEADER

    # Attempt decryption with 600,000 iterations (current standard)
    key = derive_key(passphrase, salt, iterations=PBKDF2_ITERATIONS)
    aesgcm = AESGCM(key)

    try:
        plaintext = aesgcm.decrypt(nonce, ciphertext_and_tag, aad)
    except Exception:
        # Fallback check for legacy 100,000 iterations backups
        try:
            legacy_key = derive_key(passphrase, salt, iterations=LEGACY_PBKDF2_ITERATIONS)
            legacy_aesgcm = AESGCM(legacy_key)
            plaintext = legacy_aesgcm.decrypt(nonce, ciphertext_and_tag, aad)
        except Exception as e:
            raise ValueError("FATAL: AES-256-GCM MAC authentication failed! Backup file has been tampered with or key is incorrect.") from e

    with open(out_path, 'wb') as f:
        f.write(plaintext)

if __name__ == '__main__':
    if len(sys.argv) < 4:
        print("Usage: python3 fameko_crypto.py [encrypt|decrypt] <input_file> <output_file> [passphrase|-]")
        sys.exit(1)

    mode = sys.argv[1].lower()
    in_file = sys.argv[2]
    out_file = sys.argv[3]
    pwd_raw = sys.argv[4] if len(sys.argv) >= 5 else None

    try:
        pwd = resolve_passphrase(pwd_raw)
        if mode == 'encrypt':
            encrypt_file(in_file, out_file, pwd)
            print(f"SUCCESS: Encrypted {in_file} -> {out_file}")
        elif mode == 'decrypt':
            decrypt_file(in_file, out_file, pwd)
            print(f"SUCCESS: Decrypted {in_file} -> {out_file}")
        else:
            print(f"Unknown mode: {mode}", file=sys.stderr)
            sys.exit(1)
    except Exception as e:
        print(f"ERROR: {e}", file=sys.stderr)
        sys.exit(1)
