package com.yoke.gainful.common

/**
 * Base URL used for API and asset requests.
 *
 * Native clients compile it from local.properties. Browser clients resolve the current origin so a
 * production deployment can serve the web bundle and API from the same origin.
 */
expect fun serverBaseUrl(): String
