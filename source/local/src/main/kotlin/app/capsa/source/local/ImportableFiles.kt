package app.capsa.source.local

/** What the system file picker offers for import. Android has several names for the comic formats. */
val ImportableMimeTypes: Array<String> = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "application/vnd.comicbook+zip",
    "application/x-cbz",
    "application/zip",
    "application/vnd.comicbook-rar",
    "application/x-cbr",
    "application/vnd.rar",
    "application/x-rar-compressed",
    "application/x-cb7",
    "application/x-7z-compressed",
    // Android doesn't know .cb7. This lets any unknown file be picked, and the security gate refuses the wrong ones.
    "application/octet-stream",
)
