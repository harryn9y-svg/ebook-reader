#include "books.h"

#include <archive.h>
#include <archive_entry.h>
#include <stdio.h>

// Writes the data of the entry to f.
static int copy_entry(struct archive *a, FILE *f) {
    static const int64_t max_file = 2LL * 1024 * 1024 * 1024;
    const void *block;
    size_t size;
    int64_t offset, total = 0;
    int r;
    while ((r = archive_read_data_block(a, &block, &size, &offset)) == ARCHIVE_OK || r == ARCHIVE_WARN) {
        total += (int64_t) size;
        if (total > max_file) return BOOK_ERR_CORRUPT;
        if (fwrite(block, 1, size, f) != size) return BOOK_ERR_IO;
    }
    return r == ARCHIVE_EOF ? BOOK_OK : BOOK_ERR_CORRUPT;
}

int archive_unpack(int fd, const char *out_dir, archive_wants wants, void *ctx) {
    struct archive *a = archive_read_new();
    if (!a) return BOOK_ERR_IO;
    archive_read_support_format_rar(a);
    archive_read_support_format_rar5(a);
    archive_read_support_format_7zip(a);
    if (archive_read_open_fd(a, fd, 64 * 1024) != ARCHIVE_OK) {
        // No format was recognised, so the archive must not be queried any further.
        archive_read_free(a);
        return BOOK_ERR_CORRUPT;
    }
    int code = BOOK_OK, count = 0, r;
    struct archive_entry *entry;
    while ((r = archive_read_next_header(a, &entry)) == ARCHIVE_OK || r == ARCHIVE_WARN) {
        if (archive_entry_is_encrypted(entry)) { code = BOOK_ERR_ENCRYPTED; break; }
        const char *name = archive_entry_pathname_utf8(entry);
        if (!name) name = archive_entry_pathname(entry);
        if (!name || archive_entry_filetype(entry) != AE_IFREG) continue;
        int wanted = wants(ctx, name);
        if (wanted < 0) { code = BOOK_ERR_IO; break; }
        if (!wanted) continue;
        char out[1024];
        snprintf(out, sizeof(out), "%s/%d", out_dir, count++);
        FILE *f = fopen(out, "wb");
        if (!f) { code = BOOK_ERR_IO; break; }
        code = copy_entry(a, f);
        if (fclose(f) != 0 && code == BOOK_OK) code = BOOK_ERR_IO;
        if (code != BOOK_OK) break;
    }
    if (code == BOOK_OK && r != ARCHIVE_EOF && r != ARCHIVE_OK) code = BOOK_ERR_CORRUPT;
    if (code == BOOK_ERR_CORRUPT && archive_read_has_encrypted_entries(a) > 0) code = BOOK_ERR_ENCRYPTED;
    archive_read_free(a);
    return code;
}
