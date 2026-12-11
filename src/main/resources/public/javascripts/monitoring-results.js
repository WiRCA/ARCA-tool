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

// The table of causes and corrective actions on the monitoring page

// Sorting moves the rows of causes only, so corrections have to be placed after their cause again and all rows divided
// into pages. The pagination handler in monitoring.js shows rows by their page class. A widget can be registered only
// once, but the table is replaced whenever the filter changes, so the options are read from the table.
$.tablesorter.addWidget({
    id: 'monitoring-pagination',
    format: function (tableElement) {
        var table = $(tableElement), options = table.data('monitoring');
        var rowType = options.showCauses ? 'cause' : 'correction';
        var pageClass = rowType + 's-page-';
        var currentPage = $('#pagination-' + rowType + 's li.active a').text() || '1';
        table.find('tbody tr[id^="' + rowType + '-"]').each(function (index) {
            var page = Math.floor(index / options.itemsPerPage) + 1;
            $(this).alterClass(pageClass + '*', pageClass + page).toggle(String(page) === currentPage);
            if (options.showCauses) {
                table.find('tr.correction-for-cause-' + this.id.replace('cause-', '')).hide().insertAfter(this);
            }
        });
    }
});


/**
 * Makes the loaded result table sortable, pageable and editable
 * @param options showCauses, showCorrections, itemsPerPage, urls, causeStatuses and correctionStatuses
 */
function initMonitoringResults(options) {
    var table = $('#cause-table').data('monitoring', options);

    var scoreColumn = options.showCauses && options.showCorrections ? 4 : 3;
    table.tablesorter({sortList: [[scoreColumn, 1]], widgets: ['monitoring-pagination']});

    table.find('.toggleCorrections').click(function () {
        $(this).parent().nextUntil('tr[id^="cause-"]').toggle();
    });
    $('#pagination-causes li a').click(function () {
        table.find('tr[id^="correction-"]').hide();
    });

    table.find('a.like').click(function () {
        var type = $(this).closest('tr').attr('id').split('-')[0];
        var id = $(this).closest('tr').attr('id').split('-')[1];
        var method = $(this).data('action') == 'like' ? 'PUT' : 'DELETE';
        apiRequest(method, itemUrl(type, id, '/like')).success(function (data) {
            $('#' + type + '-' + id + '-likes').text(data.count);
            $('#' + type + '-' + id + '-likebutton').toggle(!data.hasLiked || data.isOwner);
            $('#' + type + '-' + id + '-dislikebutton').toggle(data.hasLiked);
            table.trigger('update');
        });
    });

    // The API address of a cause or a corrective action
    function itemUrl(type, id, path) {
        var collection = type == 'cause' ? '/causes/' : '/corrections/';
        return options.apiUrl + collection + encodeURIComponent(id) + path;
    }

    function editableStatus(type, statuses) {
        table.find('.editable.' + type + '-status').editable(function (value) {
            var cell = $(this), oldText = this.revert;
            var id = cell.parent().attr('id').replace(type + '-', '');
            apiRequest('PUT', itemUrl(type, id, '/status'), {status: value}).success(function () {
                table.trigger('update');
            }).error(function () { cell.html(oldText); });
            return escapeHtml(statuses[value]);
        }, {
            data: function (text) {
                var choices = $.extend({}, statuses);
                $.each(statuses, function (key, label) {
                    if (escapeHtml(label) === text || label === text) { choices.selected = key; }
                });
                return choices;
            },
            type: 'select',
            onblur: 'submit',
            submit: 'ok'
        });
    }
    editableStatus('cause', options.causeStatuses);
    editableStatus('correction', options.correctionStatuses);
}
