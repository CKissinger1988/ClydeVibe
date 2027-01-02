package dev.clydevibe.ui

/** Reviewed organization of project files through the existing trusted SSH connection. */
internal object RemoteFileOrganization {
    // The remote flock and path rechecks protect against ordinary concurrent edits. flock is
    // advisory, so a process that ignores it can still race the final check and rename; this
    // helper does not claim atomic compare-and-rename protection from a hostile remote writer.
    internal val helper = """
import ctypes, fcntl, hashlib, os, stat, sys
root, action, expected, old, new, *parents = sys.argv[1:]
directory = source = None
try:
    if not root.startswith('/') or any(p in ('', '.', '..') or '/' in p for p in parents + [new]):
        raise ValueError('path')
    directory = os.open('/', os.O_RDONLY | os.O_DIRECTORY)
    for part in root.split('/')[1:] + parents:
        if not part:
            continue
        if part in ('.', '..'):
            raise ValueError('root')
        child = os.open(part, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW, dir_fd=directory)
        os.close(directory)
        directory = child
    if action == 'mkdir':
        os.mkdir(new, 0o700, dir_fd=directory)
        if not stat.S_ISDIR(os.stat(new, dir_fd=directory, follow_symlinks=False).st_mode):
            raise ValueError('directory changed')
    elif action == 'rename':
        if old in ('', '.', '..', new) or '/' in old:
            raise ValueError('source')
        source = os.open(old, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK, dir_fd=directory)
        fcntl.flock(source, fcntl.LOCK_EX | fcntl.LOCK_NB)
        def identity(s):
            return (s.st_dev, s.st_ino, s.st_mode, s.st_size, s.st_mtime_ns, s.st_ctime_ns)
        before = os.fstat(source)
        if not stat.S_ISREG(before.st_mode) or before.st_size > 16000 or before.st_nlink != 1:
            raise ValueError('source type')
        data = bytearray()
        while len(data) <= 16000:
            chunk = os.read(source, min(8192, 16001 - len(data)))
            if not chunk:
                break
            data.extend(chunk)
        if len(data) > 16000 or hashlib.sha256(data).hexdigest() != expected:
            raise ValueError('source changed')
        data.decode('utf-8')
        if identity(os.fstat(source)) != identity(before) or identity(os.stat(old, dir_fd=directory, follow_symlinks=False)) != identity(before):
            raise ValueError('source changed')
        # Linux atomic no-overwrite rename. Unsupported hosts fail closed.
        rename = ctypes.CDLL(None, use_errno=True).renameat2
        rename.argtypes = (ctypes.c_int, ctypes.c_char_p, ctypes.c_int, ctypes.c_char_p, ctypes.c_uint)
        rename.restype = ctypes.c_int
        if rename(directory, os.fsencode(old), directory, os.fsencode(new), 1) != 0:
            raise OSError(ctypes.get_errno(), 'rename')
        after = os.stat(new, dir_fd=directory, follow_symlinks=False)
        if (after.st_dev, after.st_ino, after.st_size) != (before.st_dev, before.st_ino, before.st_size):
            raise ValueError('destination changed')
    else:
        raise ValueError('operation')
    os.fsync(directory)
    print('CV_REMOTE_ORGANIZE_CONFIRMED ' + action, flush=True)
except Exception:
    print('CV_REMOTE_ORGANIZE_NOT_CONFIRMED', file=sys.stderr, flush=True)
    sys.exit(2)
finally:
    if source is not None:
        os.close(source)
    if directory is not None:
        os.close(directory)
""".trimIndent()

    fun command(profile: RemoteSshProfile, parents: List<String>, new: String,
                source: List<String>? = null, preview: RemoteReadBrowser.Preview? = null): String {
        require(profile.validationError() == null && RemoteTextEdit.eligibleCreation(parents + new))
        val action = if (source == null) "mkdir" else "rename"
        val expected = if (source == null) "-" else {
            require(source.dropLast(1) == parents && source.last() != new && preview != null &&
                RemoteTextEdit.editable(source, preview))
            RemoteTextEdit.digest(preview.text)
        }
        val quote = profile::shellQuote
        val remote = (listOf("python3", "-I", "-c", helper, profile.remotePath, action, expected,
            source?.last() ?: "-", new) + parents).joinToString(" ", transform = quote)
        return "timeout --kill-after=2s 25s ssh -T -p ${profile.port} " +
            "-o BatchMode=yes -o StrictHostKeyChecking=yes -o ConnectTimeout=8 -o ConnectionAttempts=1 " +
            "-o ServerAliveInterval=5 -o ServerAliveCountMax=2 -o ClearAllForwardings=yes -o ForwardAgent=no " +
            "-o PermitLocalCommand=no ${quote(profile.destination)} ${quote(remote)}"
    }

    fun confirmed(output: String, rename: Boolean): Boolean =
        output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList() ==
            listOf("CV_REMOTE_ORGANIZE_CONFIRMED " + if (rename) "rename" else "mkdir")
}
