package com.yoke.gainful.network

/** Browser clients keep refresh credentials in HttpOnly cookies and use dedicated auth routes. */
internal expect fun usesWebCookieAuth(): Boolean
