package com.postlain.foundation

/** Portable input bounds for content, outbox and foundation results. */
object PortableDomainValidation {
    @JvmStatic fun validContentId(id: String?): Boolean =
        id != null && id.length in 1..128 && id.all {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "._:-"
        }

    @JvmStatic fun validContentMetadata(title: String?, source: String?, kind: String?): Boolean =
        title != null && title.length <= 256 && source != null && source.length <= 128 && kind != null

    @JvmStatic fun validOutboxEvent(id: String?, kind: String?, createdAt: Long): Boolean =
        id != null && id.length in 1..96 && id.all {
            it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "._:-"
        } && kind != null && createdAt >= 0L

    @JvmStatic fun validGraphicsIdentifier(value: String?): Boolean =
        !value.isNullOrBlank() && value.length <= 128

    @JvmStatic fun validFailureDetail(value: String?, maxLength: Int): Boolean =
        !value.isNullOrBlank() && value.length <= maxLength
}
