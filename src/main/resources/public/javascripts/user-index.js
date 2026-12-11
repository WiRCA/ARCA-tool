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

$(function() {
    let shareDialog = $("#rcacase-share-dialog");
    let shareInvitedEmailInput = $("#rcacase-share-dialog-invitedEmail-input");
    let shareMessages = shareDialog.find(".alert-message");

    function showMessage(name) {
        shareMessages.stop(true, true).hide();
        $("#rcacase-share-dialog-" + name).show().delay(1700).fadeOut(1600, "linear");
    }

    // The urls contain HASH in place of the case
    function shareUrl(url, path) {
        let hash = encodeURIComponent($("#rcacase-share-dialog-rcaCaseId-input").val());
        return url.replace("HASH", hash) + (path || "");
    }

    function participantRow(participant) {
        let row = $("<tr>").data("participant", participant).append(
            $("<td>").text(participant.name),
            $("<td>").text(participant.email),
            $("<td>")
        );
        if (participant.email !== arca.currentUsername) {
            $('<a href="#" class="remove-user-share" style="color:red;">').text(arca.localization.remove)
                .appendTo(row.children().last());
        }
        return row;
    }

    shareDialog.dialog({
        autoOpen: false,
        width: 500,
        modal: true,
        buttons: [{
            text: arca.localization.close,
            click: function() {
                $( this ).dialog( "close" );
            }
        }],
        close: function() {
            $("table#rcacase-share-dialog-persons").remove();
            shareInvitedEmailInput.val("");
            shareMessages.stop(true, true).hide();
        }
    });
    shareMessages.hide();

    $("#rcacase-share-dialog-share-form").submit(function() {
        let email = $.trim(shareInvitedEmailInput.val());
        let alreadyInvited = $("table#rcacase-share-dialog-persons tr").filter(function() {
            let participant = $(this).data("participant");
            return participant && participant.email.toLowerCase() === email.toLowerCase();
        }).length > 0;

        if (email === "") {
            showMessage("invalidEmail");
        } else if (alreadyInvited) {
            showMessage("alreadyInvited");
        } else {
            apiRequest("POST", shareUrl(arca.invitationsUrl), {email: email}).success(function(participant) {
                participantRow(participant).appendTo("table#rcacase-share-dialog-persons");
                shareInvitedEmailInput.val("");
                showMessage("success");
            }).error(function(jqXHR) {
                showMessage(jqXHR.status == 400 ? "invalidEmail" : "mailFailed");
            });
        }
        return false;
    });

    $("a[id^='rcacase-share-']").click(function () {
        $("#rcacase-share-dialog-rcaCaseId-input").val($(this).data("case"));
        $.getJSON(shareUrl(arca.participantsUrl), function(participants) {
            $("table#rcacase-share-dialog-persons").remove();
            let table = $('<table id="rcacase-share-dialog-persons">').append($("<tr>").append(
                $("<th>").text(arca.localization.name),
                $("<th>").text(arca.localization.email),
                $("<th>").text(arca.localization.actions)
            ));
            participants.forEach(participant => table.append(participantRow(participant)));
            table.appendTo(shareDialog);
            shareDialog.dialog("open");
        });
    });

    shareDialog.on("click", "a.remove-user-share", function() {
        let row = $(this).closest("tr");
        let participant = row.data("participant");
        let url = participant.invited ? arca.invitationsUrl : arca.membersUrl;
        apiRequest("DELETE", shareUrl(url, "/" + encodeURIComponent(participant.id))).success(function() {
            row.remove();
        });
        return false;
    });

    // define pager options
    let pagerOptions = {
        // target the pager markup - see the HTML block below
        container: $("#pager"),
        // output string - default is '{page}/{totalPages}'; possible variables: {page}, {totalPages}, {startRow}, {endRow} and {totalRows}
        output: '{startRow} - {endRow} / {filteredRows} ({totalRows})',
        // if true, the table will remain the same height no matter how many records are displayed. The space is made up by an empty
        // table row set to a height to compensate; default is false
        fixedHeight: true,
        // remove rows from the table to speed up the sort of large tables.
        // setting this to false, only hides the non-visible rows; needed if you plan to add/remove rows with the pager enabled.
        removeRows: false
    };

    $("#casesTable").tablesorter({
        // Modified, descending
        sortList:[[1,1]],
        headers: {
            1: { sorter: "shortDate", dateFormat: "ddmmyyyy" },
            2: { sorter: "shortDate", dateFormat: "ddmmyyyy" },
            4: { sorter: false}
        }
    }).tablesorterPager(pagerOptions);
});
