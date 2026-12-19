/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

// Helpers shared by all pages

(function ($) {
    // Spring Security rejects state-changing requests without the CSRF token that the page was rendered with
    $.ajaxPrefilter(function (options, originalOptions, jqXHR) {
        if (!options.crossDomain && !/^(GET|HEAD|OPTIONS)$/i.test(options.type)) {
            jqXHR.setRequestHeader(
                $('meta[name="csrf-header"]').attr('content'), $('meta[name="csrf-token"]').attr('content')
            );
        }
    });
})(jQuery);


/**
 * Sends a request to the JSON API described in openapi.yaml
 * @param method the HTTP method, for example 'PUT'
 * @param url the address of the resource
 * @param body optional, sent as JSON
 * @param ownErrors optional, true if the caller shows the errors itself instead of the general error message
 * @return the jqXHR of the request
 */
function apiRequest(method, url, body, ownErrors) {
    var options = {type: method, url: url, dataType: 'json', ownErrors: !!ownErrors};
    if (body !== undefined) {
        options.contentType = 'application/json';
        options.data = JSON.stringify(body);
    }
    return $.ajax(options);
}


/**
 * The explanation of a failed API request, as given in the problem details of the response
 * @param jqXHR the failed request
 * @return string
 */
function apiErrorDetail(jqXHR) {
    try {
        var problem = $.parseJSON(jqXHR.responseText);
        if (problem && problem.detail) { return problem.detail; }
    } catch (e) {
        // Not a problem document; fall back to the status text
    }
    return jqXHR.statusText;
}


/**
 * Escapes text for use in HTML content and attribute values
 * @param text the text to escape
 * @return string
 */
function escapeHtml(text) {
    return String(text).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}
