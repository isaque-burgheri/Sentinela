"""Recoverable signing backup. Passwords never enter command arguments or Git."""
import argparse
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.scrypt import Scrypt

MAGIC = b'SENTINELA-SIGNING-1\n'
ROOT = Path(__file__).resolve().parent.parent

def derive(password, salt):
    return Scrypt(salt=salt, length=32, n=2**17, r=8, p=1).derive(password.encode('utf-8'))

def encrypt(payload, password):
    salt, nonce = os.urandom(16), os.urandom(12)
    return MAGIC+salt+nonce+AESGCM(derive(password,salt)).encrypt(nonce,payload,MAGIC+salt)

def decrypt(blob,password):
    if not blob.startswith(MAGIC): raise ValueError('Formato desconhecido')
    data=blob[len(MAGIC):];salt,nonce=data[:16],data[16:28]
    return AESGCM(derive(password,salt)).decrypt(nonce,data[28:],MAGIC+salt)

def ask_password(gui,confirm=False):
    if gui:
        import tkinter as tk
        from tkinter import simpledialog
        root=tk.Tk();root.withdraw();root.attributes('-topmost',True)
        try:
            password=simpledialog.askstring('Backup SENTINELA','Escolha uma senha de recuperação (mínimo 16 caracteres).\nGuarde fora deste PC e do GitHub. Não envie no chat.',show='*',parent=root)
            if password is None: raise SystemExit('Cancelado; nenhum backup publicado.')
            if confirm:
                again=simpledialog.askstring('Confirmar senha','Digite novamente a senha de recuperação:',show='*',parent=root)
                if password!=again: raise SystemExit('Senhas diferentes; execute novamente.')
        finally: root.destroy()
    else:
        password=getpass.getpass('Senha de recuperação: ')
        if confirm and password!=getpass.getpass('Confirme: '): raise SystemExit('Senhas diferentes')
    if confirm and len(password)<16: raise SystemExit('Use pelo menos 16 caracteres.')
    return password

def original_credentials():
    folder=Path(os.environ['LOCALAPPDATA'])/'Sentinela'/'signing'
    # DPAPI decrypted only inside this subprocess; captured in memory, never printed.
    command="$c=Import-Clixml -LiteralPath (Join-Path $env:LOCALAPPDATA 'Sentinela\\signing\\credential.xml'); [Console]::Write($c.GetNetworkCredential().Password)"
    result=subprocess.run(['powershell.exe','-NoProfile','-Command',command],capture_output=True,check=True)
    password=result.stdout.decode('ascii')
    key=(folder/'sentinela.jks').read_bytes()
    if not password or not key: raise ValueError('Assinatura original incompleta')
    return key,password

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action',choices=['create','restore','self-test'])
    parser.add_argument('--gui',action='store_true')
    parser.add_argument('--file',type=Path,default=ROOT/'recovery'/'signing-backup.enc')
    parser.add_argument('--output',type=Path)
    args=parser.parse_args()
    if args.action=='self-test':
        data=b'fake key and password for test only'; blob=encrypt(data,'test password 123456')
        assert decrypt(blob,'test password 123456')==data
        for altered,pw in [(blob,'incorrect'),(blob[:-1]+bytes([blob[-1]^1]),'test password 123456')]:
            try: decrypt(altered,pw)
            except Exception: pass
            else: raise AssertionError('Falha na autenticação criptográfica')
        print('APROVADO: restauração, senha incorreta e adulteração.');return
    password=ask_password(args.gui,args.action=='create')
    if args.action=='create':
        if args.file.exists(): raise SystemExit('Backup já existe; não sobrescrevemos.')
        key,storepass=original_credentials()
        payload=json.dumps({'format':1,'alias':'sentinela','keystore':base64.b64encode(key).decode('ascii'),'store_password':storepass,'key_password':storepass,'key_sha256':hashlib.sha256(key).hexdigest()}).encode('utf-8')
        blob=encrypt(payload,password)
        recovered=json.loads(decrypt(blob,password))
        assert base64.b64decode(recovered['keystore'])==key and recovered['store_password']==storepass
        args.file.parent.mkdir(parents=True,exist_ok=True)
        with args.file.open('xb') as f:f.write(blob)
        print('Backup criptografado criado; restauração em memória conferida. Nenhum segredo em texto puro salvo.')
    else:
        if not args.output: raise SystemExit('Informe --output apontando para pasta privada fora do repositório.')
        destination=args.output.resolve()
        if destination.is_relative_to(ROOT.resolve()): raise SystemExit('Destino deve ficar fora do repositório.')
        data=json.loads(decrypt(args.file.read_bytes(),password));key=base64.b64decode(data['keystore'])
        if hashlib.sha256(key).hexdigest()!=data['key_sha256']:raise ValueError('Integridade da chave inválida')
        if destination.exists():raise SystemExit('Destino já existe; não sobrescrevemos.')
        destination.mkdir(parents=True)
        (destination/'sentinela.jks').write_bytes(key)
        # Recreate DPAPI credential for the NEW Windows user, without writing cleartext.
        command="$p=[Console]::In.ReadToEnd(); $s=ConvertTo-SecureString $p -AsPlainText -Force; [pscredential]::new('sentinela',$s) | Export-Clixml -LiteralPath (Join-Path $env:SENTINELA_RESTORE_DIR 'credential.xml')"
        env=os.environ.copy();env['SENTINELA_RESTORE_DIR']=str(destination)
        subprocess.run(['powershell.exe','-NoProfile','-Command',command],input=data['store_password'].encode('ascii'),env=env,capture_output=True,check=True)
        print('Assinatura restaurada; senha protegida por DPAPI do usuário atual. Preserve a senha do backup separadamente.')

if __name__=='__main__':
    try: main()
    except Exception as error: raise SystemExit('Falha: '+type(error).__name__+'. Nenhuma senha será exibida.')
