"""Run the SFTP integration test over loopback. Requires Paramiko on the test host."""
import base64
import hashlib
import os
from pathlib import Path
import socket
import subprocess
import tempfile
import threading

import paramiko


class Auth(paramiko.ServerInterface):
    def check_auth_password(self, username, password):
        if (username, password) == ("gltest", "test-password"):
            return paramiko.AUTH_SUCCESSFUL
        return paramiko.AUTH_FAILED

    def check_channel_request(self, kind, channel_id):
        return paramiko.OPEN_SUCCEEDED if kind == "session" else paramiko.OPEN_FAILED_ADMINISTRATIVELY_PROHIBITED


class Files(paramiko.SFTPServerInterface):
    def __init__(self, server, root):
        super().__init__(server)
        self.root = Path(root).resolve()

    def path(self, remote):
        target = (self.root / remote.lstrip("/")).resolve()
        if not target.is_relative_to(self.root):
            raise PermissionError(remote)
        return target

    def list_folder(self, remote):
        try:
            return [paramiko.SFTPAttributes.from_stat(file.stat(), file.name)
                    for file in self.path(remote).iterdir()]
        except OSError as error:
            return paramiko.SFTPServer.convert_errno(error.errno or 13)

    def stat(self, remote):
        try:
            return paramiko.SFTPAttributes.from_stat(self.path(remote).stat())
        except OSError as error:
            return paramiko.SFTPServer.convert_errno(error.errno or 13)

    lstat = stat

    def open(self, remote, flags, attributes):
        try:
            descriptor = os.open(self.path(remote), flags, 0o600)
            stream = os.fdopen(descriptor, "wb" if flags & os.O_WRONLY else "rb")
            handle = paramiko.SFTPHandle(flags)
            handle.readfile = stream
            handle.writefile = stream
            return handle
        except OSError as error:
            return paramiko.SFTPServer.convert_errno(error.errno or 13)

    def mkdir(self, remote, attributes):
        try:
            self.path(remote).mkdir()
            return paramiko.SFTP_OK
        except OSError as error:
            return paramiko.SFTPServer.convert_errno(error.errno or 13)


def main():
    with tempfile.TemporaryDirectory() as directory, socket.socket() as listener:
        (Path(directory) / "hello.txt").write_text("sftp fixture")
        host_key = paramiko.RSAKey.generate(2048)
        digest = hashlib.sha256(host_key.asbytes()).digest()
        fingerprint = "SHA256:" + base64.b64encode(digest).decode().rstrip("=")
        listener.bind(("127.0.0.1", 0))
        listener.listen()
        port = listener.getsockname()[1]

        def serve():
            for _ in range(2):
                client, _ = listener.accept()
                with paramiko.Transport(client) as transport:
                    transport.add_server_key(host_key)
                    transport.set_subsystem_handler("sftp", paramiko.SFTPServer, Files, root=directory)
                    try:
                        transport.start_server(server=Auth())
                    except (paramiko.SSHException, EOFError):
                        # The negative test disconnects during host-key verification.
                        continue
                    while transport.is_active():
                        threading.Event().wait(.05)

        threading.Thread(target=serve, daemon=True).start()
        classpath = os.pathsep.join(["build/verification", *map(str, Path("libs").glob("*.jar"))])
        subprocess.run(["java", "-cp", classpath, "com.gl.files.SftpTest", str(port), fingerprint],
                       check=True, timeout=45)


if __name__ == "__main__":
    main()
