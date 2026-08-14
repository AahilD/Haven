package com.haven.app.util

import java.text.SimpleDateFormat

/**
 * `ThreadLocal.get()` comes back as a Kotlin platform type, so every call site warned about
 * calling into a possibly-null receiver. `withInitial` can never hand back null, so this states
 * that once rather than sprinkling `!!` through the date code — which is exactly the code that
 * produced the due-date and timezone bugs, and is better left readable.
 */
val ThreadLocal<SimpleDateFormat>.fmt: SimpleDateFormat get() = get()!!
