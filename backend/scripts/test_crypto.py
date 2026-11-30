#!/usr/bin/env python3
"""
Fameko AES-256-GCM Backup Encryption Test Suite
Validates all execution paths, error conditions, and cryptographic properties.
"""

import sys
import os
import tempfile
import subprocess
from fameko_crypto import (
    encrypt_file, decrypt_file, derive_key,
    PBKDF2_ITERATIONS, LEGACY_PBKDF2_ITERATIONS, MAGIC_HEADER
)

def run_test_suite():
    print("===============================================================")
    print(" FAMEKO AES-256-GCM CRYPTOGRAPHIC & INTEGRITY TEST SUITE")
    print("===============================================================")

    passphrase = "ProductionTestSecretPassphrase2026!"
    wrong_passphrase = "IncorrectSecretPassphrase!"
    sample_data = b"CREATE TABLE fameko_test (id INT PRIMARY KEY, data TEXT);\nINSERT INTO fameko_test VALUES (1, 'Sensitive Data Sample');\n"

    with tempfile.TemporaryDirectory() as tmpdir:
        in_file = os.path.join(tmpdir, "test_input.dump")
        enc_file = os.path.join(tmpdir, "test_input.dump.enc")
        dec_file = os.path.join(tmpdir, "test_output.dump")

        with open(in_file, "wb") as f:
            f.write(sample_data)

        # 1. Roundtrip Encryption & Decryption (600,000 Iterations)
        print("\n[TEST 1] Standard AES-256-GCM Encryption & Decryption Roundtrip (600,000 PBKDF2 iterations)...")
        encrypt_file(in_file, enc_file, passphrase)
        decrypt_file(enc_file, dec_file, passphrase)
        with open(dec_file, "rb") as f:
            restored = f.read()
        assert restored == sample_data, "Restored data does not match original plaintext!"
        print(" -> PASSED: Plaintext decrypted cleanly and matches original.")

        # 2. File Header & Cryptographic Property Verification
        print("\n[TEST 2] Verifying File Structure & Nonce/Salt Randomness...")
        with open(enc_file, "rb") as f:
            raw_enc = f.read()
        magic = raw_enc[:4]
        salt = raw_enc[4:20]
        nonce = raw_enc[20:32]
        ciphertext_and_tag = raw_enc[32:]
        tag = ciphertext_and_tag[-16:]

        assert magic == b"FAM2", f"Header magic expected FAM2, got {magic}"
        assert len(salt) == 16, f"Salt length expected 16, got {len(salt)}"
        assert len(nonce) == 12, f"Nonce length expected 12, got {len(nonce)}"
        assert len(tag) == 16, f"Tag length expected 16, got {len(tag)}"

        # Encrypt again to ensure salt & nonce are fresh
        enc_file2 = os.path.join(tmpdir, "test_input2.dump.enc")
        encrypt_file(in_file, enc_file2, passphrase)
        with open(enc_file2, "rb") as f:
            raw_enc2 = f.read()
        salt2 = raw_enc2[4:20]
        nonce2 = raw_enc2[20:32]
        assert salt != salt2, "Salt was not randomized between encryptions!"
        assert nonce != nonce2, "Nonce was not randomized between encryptions!"
        print(" -> PASSED: Salt (16B), Nonce (12B), Tag (16B), Magic (4B FAM2) are valid and unique per run.")

        # 3. Environment Variable Secret Resolution & CLI Invocation
        print("\n[TEST 3] CLI Invocation with BACKUP_ENCRYPTION_KEY environment variable...")
        env_enc = os.path.join(tmpdir, "env_test.enc")
        env_dec = os.path.join(tmpdir, "env_test.dec")

        env = os.environ.copy()
        env["BACKUP_ENCRYPTION_KEY"] = passphrase

        p1 = subprocess.run(
            [sys.executable, os.path.join(os.path.dirname(__file__), "fameko_crypto.py"), "encrypt", in_file, env_enc, "-"],
            env=env, capture_output=True, text=True
        )
        assert p1.returncode == 0, f"Encrypt CLI failed: {p1.stderr}"

        p2 = subprocess.run(
            [sys.executable, os.path.join(os.path.dirname(__file__), "fameko_crypto.py"), "decrypt", env_enc, env_dec, "-"],
            env=env, capture_output=True, text=True
        )
        assert p2.returncode == 0, f"Decrypt CLI failed: {p2.stderr}"
        with open(env_dec, "rb") as f:
            assert f.read() == sample_data
        print(" -> PASSED: Secrets passed via environment variables without command-line argument exposure.")

        # 4. Legacy 100,000 Iteration Backup Decryption Fallback
        print("\n[TEST 4] Legacy 100,000 Iteration Backup Compatibility...")
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        leg_salt = os.urandom(16)
        leg_nonce = os.urandom(12)
        leg_key = derive_key(passphrase, leg_salt, iterations=LEGACY_PBKDF2_ITERATIONS)
        leg_aesgcm = AESGCM(leg_key)
        leg_ct = leg_aesgcm.encrypt(leg_nonce, sample_data, b"FAM2")
        leg_file = os.path.join(tmpdir, "legacy_100k.enc")
        leg_dec = os.path.join(tmpdir, "legacy_100k.dec")
        with open(leg_file, "wb") as f:
            f.write(b"FAM2" + leg_salt + leg_nonce + leg_ct)

        decrypt_file(leg_file, leg_dec, passphrase)
        with open(leg_dec, "rb") as f:
            assert f.read() == sample_data
        print(" -> PASSED: Legacy 100k PBKDF2 backups decrypt correctly.")

        # 5. Wrong Passphrase Rejection
        print("\n[TEST 5] Fail-closed: Decryption with Incorrect Passphrase...")
        wrong_out = os.path.join(tmpdir, "should_not_exist_wrong.dec")
        try:
            decrypt_file(enc_file, wrong_out, wrong_passphrase)
            assert False, "Decryption with wrong passphrase should have raised ValueError!"
        except ValueError as e:
            assert "FATAL: AES-256-GCM MAC authentication failed" in str(e)
            assert not os.path.exists(wrong_out), "Plaintext output file MUST NOT be created on MAC failure!"
        print(" -> PASSED: Wrong passphrase fails closed without exposing plaintext.")

        # 6. Altered Ciphertext / MAC Tag Tampering Rejection
        print("\n[TEST 6] Fail-closed: Decryption with Altered Ciphertext / Tag...")
        tampered_bytes = bytearray(raw_enc)
        tampered_bytes[-5] ^= 0xFF # Corrupt ciphertext byte near tag
        tampered_file = os.path.join(tmpdir, "tampered.enc")
        tampered_out = os.path.join(tmpdir, "should_not_exist_tampered.dec")
        with open(tampered_file, "wb") as f:
            f.write(tampered_bytes)

        try:
            decrypt_file(tampered_file, tampered_out, passphrase)
            assert False, "Decryption of tampered ciphertext should have raised ValueError!"
        except ValueError as e:
            assert "FATAL: AES-256-GCM MAC authentication failed" in str(e)
            assert not os.path.exists(tampered_out), "Plaintext output file MUST NOT be created on MAC failure!"
        print(" -> PASSED: Tampered ciphertext rejected and failed closed.")

        # 7. Altered Header Magic Rejection
        print("\n[TEST 7] Fail-closed: Decryption with Invalid Header Magic...")
        bad_magic_bytes = bytearray(raw_enc)
        bad_magic_bytes[:4] = b"BADM"
        bad_magic_file = os.path.join(tmpdir, "bad_magic.enc")
        bad_magic_out = os.path.join(tmpdir, "should_not_exist_bad_magic.dec")
        with open(bad_magic_file, "wb") as f:
            f.write(bad_magic_bytes)

        try:
            decrypt_file(bad_magic_file, bad_magic_out, passphrase)
            assert False, "Decryption with bad magic should have raised ValueError!"
        except ValueError as e:
            assert "Invalid Fameko backup header magic" in str(e)
            assert not os.path.exists(bad_magic_out)
        print(" -> PASSED: Invalid header magic rejected immediately.")

        # 8. Truncated & Empty File Rejection
        print("\n[TEST 8] Fail-closed: Truncated & Empty Input Files...")
        trunc_file = os.path.join(tmpdir, "trunc.enc")
        trunc_out = os.path.join(tmpdir, "should_not_exist_trunc.dec")
        with open(trunc_file, "wb") as f:
            f.write(raw_enc[:20]) # Only 20 bytes (less than 48-byte header+tag min)

        try:
            decrypt_file(trunc_file, trunc_out, passphrase)
            assert False, "Truncated file decryption should have raised ValueError!"
        except ValueError as e:
            assert "File too short" in str(e)
            assert not os.path.exists(trunc_out)

        empty_file = os.path.join(tmpdir, "empty.enc")
        empty_out = os.path.join(tmpdir, "should_not_exist_empty.dec")
        with open(empty_file, "wb") as f:
            f.write(b"")

        try:
            decrypt_file(empty_file, empty_out, passphrase)
            assert False, "Empty file decryption should have raised ValueError!"
        except ValueError as e:
            assert "File too short" in str(e)
            assert not os.path.exists(empty_out)
        print(" -> PASSED: Truncated and empty files rejected.")

    print("\n===============================================================")
    print(" ALL CRYPTOGRAPHIC & INTEGRITY TESTS PASSED SUCCESSFULLY!")
    print("===============================================================\n")

if __name__ == "__main__":
    run_test_suite()
