package com.nandi.assistant.brand

/** Names shown to the people using the app. One place, so a different client can be branded by editing this file. */
object BrandConfig {
    /** What the assistant is called, in the prompt and on screen. Not editable inside the app. */
    const val ASSISTANT_NAME = "Nandi"

    const val COMPANY_NAME = "NandiVex Technologies"
    const val COMPANY_SITE = "nandivex.com"
    /** Where the bug report form is sent. The team reads the reports on the NandiVex platform. */
    const val BUG_REPORT_URL = "https://app.nandivex.com/api/public/nandi/bug-reports"
    const val DEVELOPED_BY = "Developed by $COMPANY_NAME"
}
