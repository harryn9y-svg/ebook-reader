#pragma once
#include <stddef.h>

// Result codes, mirrored in NativeBooks.kt.
enum { BOOK_OK = 0, BOOK_ERR_IO = 1, BOOK_ERR_CORRUPT = 2, BOOK_ERR_ENCRYPTED = 3, BOOK_ERR_UNSUPPORTED = 4 };

// Files are read from fd, which is at the beginning and stays open.

// Unpacks a Kindle book (MOBI, PRC, AZW, AZW3) to out_dir as HTML, CSS, images, content.opf and toc.ncx.
int kindle_unpack(int fd, const char *out_dir);

// Goes through a RAR or 7Z archive and unpacks the files that [wants] answers 1 for to out_dir as "0", "1", ...
// It answers 0 for the others and less to give up. Files come in the order of the archive.
typedef int (*archive_wants)(void *ctx, const char *name);
int archive_unpack(int fd, const char *out_dir, archive_wants wants, void *ctx);

int write_file(const char *dir, const char *name, const void *data, size_t size);
