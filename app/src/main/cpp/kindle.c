#include "books.h"

#include <mobi.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

int write_file(const char *dir, const char *name, const void *data, size_t size) {
    char path[1024];
    int n = snprintf(path, sizeof(path), "%s/%s", dir, name);
    if (n < 0 || (size_t) n >= sizeof(path)) return BOOK_ERR_IO;
    FILE *f = fopen(path, "wb");
    if (!f) return BOOK_ERR_IO;
    size_t written = size ? fwrite(data, 1, size, f) : 0;
    if (fclose(f) != 0 || written != size) return BOOK_ERR_IO;
    return BOOK_OK;
}

static int to_code(MOBI_RET ret) {
    switch (ret) {
        case MOBI_SUCCESS: return BOOK_OK;
        case MOBI_FILE_ENCRYPTED: return BOOK_ERR_ENCRYPTED;
        case MOBI_FILE_UNSUPPORTED: return BOOK_ERR_UNSUPPORTED;
        case MOBI_FILE_NOT_FOUND: return BOOK_ERR_IO;
        default: return BOOK_ERR_CORRUPT;
    }
}

static int write_parts(const MOBIPart *part, const char *prefix, const char *out_dir) {
    char name[64];
    for (; part; part = part->next) {
        if (!part->data || part->size == 0) continue;
        MOBIFileMeta meta = mobi_get_filemeta_by_type(part->type);
        if (meta.type == T_OPF) {
            snprintf(name, sizeof(name), "content.opf");
        } else if (meta.type == T_NCX) {
            // The OPF manifest refers to the NCX by its resource name, keep it.
            snprintf(name, sizeof(name), "%s%05zu.ncx", prefix, part->uid);
        } else {
            snprintf(name, sizeof(name), "%s%05zu.%s", prefix, part->uid, meta.extension);
        }
        int code = write_file(out_dir, name, part->data, part->size);
        if (code != BOOK_OK) return code;
    }
    return BOOK_OK;
}

int kindle_unpack(int fd, const char *out_dir) {
    MOBIData *m = mobi_init();
    if (!m) return BOOK_ERR_IO;
    MOBIRawml *raw = NULL;
    int own = dup(fd);
    FILE *f = own < 0 ? NULL : fdopen(own, "rb");
    if (!f && own >= 0) close(own);
    int code = f ? to_code(mobi_load_file(m, f)) : BOOK_ERR_IO;
    if (f) fclose(f);
    if (code == BOOK_OK && mobi_is_encrypted(m)) code = BOOK_ERR_ENCRYPTED;
    if (code == BOOK_OK) {
        raw = mobi_init_rawml(m);
        code = raw ? to_code(mobi_parse_rawml(raw, m)) : BOOK_ERR_IO;
    }
    if (code == BOOK_OK) code = write_parts(raw->markup, "part", out_dir);
    // The first flow is the raw markup itself.
    if (code == BOOK_OK && raw->flow) code = write_parts(raw->flow->next, "flow", out_dir);
    if (code == BOOK_OK) code = write_parts(raw->resources, "resource", out_dir);
    mobi_free_rawml(raw);
    mobi_free(m);
    return code;
}
