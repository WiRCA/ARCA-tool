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

// AJAX functions //

// Tell about every change that could not be saved. Requests that end because the page is being left are not failures.
(function ($) {
    var leaving = false;
    $(window).bind('beforeunload', function () { leaving = true; });

    $(document).ajaxError(function (event, jqXHR, settings) {
        // A dialog that shows its own error, such as the classification dialogs, sends ownErrors
        if (!/^(GET|HEAD)$/i.test(settings.type) && !settings.ownErrors && !leaving) {
            $('#change-failed-message').show();
        }
    });
})(jQuery);


/**
 * The API address of a cause
 * @param causeId the id of the cause
 * @param subresource optional path after the cause, for example '/like'
 * @return string
 */
function causeUrl(causeId, subresource) {
    return arca.urls.api + '/causes/' + encodeURIComponent(causeId) + (subresource || '');
}


/**
 * Sends an AJAX request for adding a new cause, reads data from #causeName, #add-causeClassification-{1, 2}
 */
function addNewCause() {
    var name = $.trim($("#causeName").val());
    if (name == undefined || name == "") {
        $("#causeName").parents(".clearfix").addClass("error");
        return;
    } else {
        $("#causeName").parents(".clearfix").removeClass("error");
    }

    radmenu_fadeOut();
    $("#addcause-modal").modal('hide');

    var classify = false;

    apiRequest('POST', causeUrl(selectedNode.id, '/children'), {name: name, classify: classify});
}


/**
 * Sends an AJAX request for adding and classifying a new cause, reads data from #causeName,
 * #add-causeClassification-{1, 2}
 */
function addNewCauseAndClassify() {
    var name = $.trim($("#causeName").val());
    if (name == undefined || name == "") {
        $("#causeName").parents(".clearfix").addClass("error");
        return;
    } else {
        $("#causeName").parents(".clearfix").removeClass("error");
    }

    radmenu_fadeOut();
    $("#addcause-modal").modal('hide');

    var classify = true;

    apiRequest('POST', causeUrl(selectedNode.id, '/children'), {name: name, classify: classify});
}


/**
 * Sends an AJAX request for renaming a cause, reads data from #renamedName
 */
function renameCause() {
    var name = $.trim($("#renamedName").val());
    if (name == undefined || name == "") {
        $("#renamedName").parents(".clearfix").addClass("error");
        return;
    } else {
        $("#renamedName").parents(".clearfix").removeClass("error");
    }
    radmenu_fadeOut();
    $("#renameCause-modal").modal('hide');
    apiRequest('PATCH', causeUrl(selectedNode.id), {name: name});
}


/**
 * Sends an AJAX request for liking a cause
 * @param selected the selected node
 */
function likeCause(selected) {
    if (arca.ownerId != arca.currentUser) {
        radmenu_fadeOut();
    }

    apiRequest('PUT', causeUrl(selected.id, '/like')).success(function (result) {
        selected.data.hasUserLiked = result.hasLiked;
        selected.data.likeCount = result.count;
    });
}


/**
 * Sends an AJAX request for disliking (unliking) a cause
 * @param selected the selected node
 */
function dislikeCause(selected) {
    if (arca.ownerId != arca.currentUser) {
        radmenu_fadeOut();
    }

    apiRequest('DELETE', causeUrl(selected.id, '/like')).success(function (result) {
        selected.data.hasUserLiked = result.hasLiked;
        selected.data.likeCount = result.count;
    });
}


/**
 * Sends an AJAX request for adding a corrective idea
 * Reads data from #ideaName, #ideaDescription
 */
function addCorrectiveIdea() {
    var name = $("#ideaName").val();
    if (name == undefined || name == "") {
        $("#ideaName").parents(".clearfix").addClass("error");
        return;
    } else {
        $("#ideaName").parents(".clearfix").removeClass("error");
    }

    var description = $("#ideaDescription").val();
    if (description == undefined || description == "") {
        $("#ideaDescription").parents(".clearfix").addClass("error");
        return;
    } else {
        $("#ideaDescription").parents(".clearfix").removeClass("error");
    }

    apiRequest('POST', causeUrl(selectedNode.id, '/corrections'), {name: name, description: description})
        .success(function () {
            radmenu_fadeOut();
            $("#addcorrection-modal").modal('hide');
            $("#correction-help-message").show();
            $("#correction-help-message").delay(1700).fadeOut(1600, "linear");
        });
}


/**
 * Sends an AJAX request for editing a classification
 * Reads data from #edit-classification{Id, Title, Type, Abbreviation, Explanation}
 * @return boolean
 */
function editClassification() {
    var id = $('#edit-classificationId').val();
    var name = $('#edit-classificationTitle').val();
    var type = $('#edit-classificationType').val();
    var abbreviation = $('#edit-classificationAbbreviation').val();
    var explanation = $('#edit-classificationExplanation').val();
    apiRequest(
        'PUT',
        arca.urls.classifications + '/' + encodeURIComponent(id),
        {name: name, dimension: type, abbreviation: abbreviation, explanation: explanation},
        true
    ).success(function () {
        $('#editClassification-modal').modal('hide');
    }).error(function (jqXHR) {
        $('#editClassification-modal .error-field').text(apiErrorDetail(jqXHR)).show();
    });
    return false;
}


/**
 * Sends an AJAX request for adding a new classification
 * Reads data from $classification{Name, Type, Abbreviation, Explanation}
 * @return boolean
 */
function addClassification() {
    var name = $('#classificationName').val();
    var type = $('#classificationType').val();
    var abbreviation = $('#classificationAbbreviation').val();
    var explanation = $('#classificationExplanation').val();
    apiRequest(
        'POST',
        arca.urls.classifications,
        {name: name, dimension: type, abbreviation: abbreviation, explanation: explanation},
        true
    ).success(function () {
        $('#addClassification-modal').modal('hide');
    }).error(function (jqXHR) {
        $('#addClassification-modal .error-field').text(apiErrorDetail(jqXHR)).show();
    });
    return false;
}


/**
 * Sends an AJAX request for removing a classification
 * Reads data from #remove-classificationId
 * @return boolean
 */
function removeClassification() {
    var id = $('#remove-classificationId').val();
    apiRequest('DELETE', arca.urls.classifications + '/' + encodeURIComponent(id), undefined, true).success(function () {
        $('#removeClassification-modal').modal('hide');
    }).error(function (jqXHR) {
        $('#removeClassification-modal .error-field').text("Error: " + apiErrorDetail(jqXHR)).show();
    });
    return false;
}


/**
 * Sends an AJAX request for (re)classifying a cause
 */
function tagCause() {
    // The resulting event updates the node
    apiRequest(
        'PUT',
        causeUrl(selectedNode.id, '/classifications'),
        {classifications: constructClassificationPairs()}
    ).success(function () {
        $('#tagcause-modal').modal('hide');
    });
}