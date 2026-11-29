package com.modernsmbsync.domain.model

/** Formats smbj dialect names such as `SMB_3_1_1` as `SMB 3.1.1`. */
fun displayDialect(dialect: String): String = Regex("""^SMB_(\d+(?:_\d+)*)$""").matchEntire(dialect)
    ?.let { "SMB " + it.groupValues[1].replace('_', '.') } ?: dialect
