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

// Event stream functions for RCA cases

/**
 * Updates the page after a change. The changed cause may already be missing, if it has been deleted at the same time.
 * @param data JSON data as returned from the event stream
 */
function handleEvent(data) {
    if (data.type === 'deletecauseevent') {
        fd.graph.removeNode(data.causeId);
        fd.plot();
        $("div.node#" + data.causeId).remove();
    }

    else if (data.type === 'deleterelationevent') {
        if (fd.graph.getAdjacence(data.causeId, data.toId)) {
            fd.graph.removeAdjacence(data.causeId, data.toId);
            fd.plot();
        }
    }

    else if (data.type === 'addrelationevent') {
        addRelationHandler(data);
    }

    else if (data.type === 'addcorrectionevent') {
        $("#" + data.correctionTo).addClass('corrected');
        fd.plot();
    }

    else if (data.type === 'addcauseevent') {
        addCauseHandler(data);
    }

    else if (data.type === 'causeRenameEvent') {
        causeRenameHandler(data);
    }

    else if (data.type === 'amountOfLikesEvent') {
        var likedNode = fd.graph.getNode(data.causeId);
        if (!likedNode) { return; }
        likedNode.data.likeCount = parseInt(data.amountOfLikes);
        updateLikes(data.causeId, data.amountOfLikes);
    }

    else if (data.type === 'nodemovedevent') {
        nodeMoveHandler(data);
    }

    else if (data.type === 'addclassificationevent') {
        insertClassificationHandler(data);
    }

    else if (data.type == 'editclassificationevent') {
        editClassificationHandler(data);
    }

    else if (data.type == 'removeclassificationevent') {
        removeClassificationHandler(data);
    }

    else if (data.type == 'causeclassificationevent') {
        causeClassificationHandler(data);
    }
}


/**
 * Reads events from the AJAX event stream and processes them.
 */
function readEventStream() {
    $.ajax({
        url: arca.urls.events + '?after=' + encodeURIComponent(arca.lastReceived),
        dataType: 'json',
        success: function (events) {
            $.each(events, function (i, event) {
                arca.lastReceived = event.id;
                // One failing event must not end the live updates
                try {
                    handleEvent(event.data);
                } catch (e) {
                    if (window.console) { console.error('Event ' + event.data.type + ' failed', e); }
                }
            });

            // Use setTimeout instead of a normal call to prevent recursion
            setTimeout(readEventStream, 4);
        },

        error: function (jqXHR, status, error) {
            // 401: the session has ended; reloading leads to the login and then back to the case
            // 410: the server no longer has the events after lastReceived, for example after a restart
            if (jqXHR.status == 401 || jqXHR.status == 410) {
                window.location.reload();
                return;
            }

            // Access to the case has been revoked or the case no longer exists
            if (jqXHR.status == 403 || jqXHR.status == 404) { return; }

            // In an error state, wait one second before making another connection
            setTimeout(readEventStream, 1000);
        }
    });
}


/**
 * Adds a relation between two nodes, used as a stream event handler
 * @param data JSON data as returned from the
 */
function addRelationHandler(data) {
    if (!fd.graph.getNode(data.causeTo) || !fd.graph.getNode(data.causeFrom)) { return; }
    if (fd.graph.getAdjacence(data.causeTo, data.causeFrom)) { return; }
    fd.graph.addAdjacence(
        fd.graph.getNode(data.causeTo),
        fd.graph.getNode(data.causeFrom),
        {
            "$type": "relationArrow",
            "$direction": [data.causeTo, data.causeFrom],
            "$dim": 15,
            "$color": "#23A4FF",
            "weight": 1
        }
    );

    fd.plot();
}


/**
 * Adds a cause to the graph, used as a stream event handler
 * @param data JSON data as returned from the event stream
 */
function addCauseHandler(data) {
    // The page may have been loaded after the cause was added
    if (fd.graph.getNode(data.causeTo)) { return; }
    if (!fd.graph.getNode(data.causeFrom)) { return; }

    resetNodeEdges(selectedNode);
    var newNode = {
        "id": data.causeTo,
        "name": data.text,
        "data": {
            "parent": data.causeFrom,
            "creatorId": '' + data.creatorId,
            "likeCount": 0,
            "hasUserLiked": false,
            "classifications": []
        },
        "adjacencies": []
    };
    arca.graphJson.push(newNode);

    var oldNode = fd.graph.getNode(data.causeFrom);
    var newNodesXCoordinate = parseInt(data.x);
    var newNodesYCoordinate = parseInt(data.y);
    fd.graph.addAdjacence(oldNode, newNode);
    newNode = fd.graph.getNode(data.causeTo);
    newNode.data.nodeLevel = oldNode.data.nodeLevel + 1;
    newNode.setPos(oldNode.getPos('end'), 'current');
    newNode.getPos('end').y = oldNode.getPos('end').y + newNodesYCoordinate;
    newNode.getPos('end').x = oldNode.getPos('end').x + newNodesXCoordinate;
    newNode.data.xCoordinate = newNode.getPos('end').x;
    newNode.data.yCoordinate = newNode.getPos('end').y;
    fd.plot();
    fd.animate({
        modes: ['linear'],
        transition: $jit.Trans.Elastic.easeOut,
        duration: 1500
    });
    applyZoom(1, false); // refresh zooming for the new node
    $("#infovis-label div.node").disableSelection();

    if (data.classify == true && arca.currentUser == newNode.data.creatorId && arca.currentUser != null) {
        selectedNode = newNode;
        $('#tagcause-modal').modal('show');
        populateTagEditor();
    }
}


/**
 * Renames a cause, used as a stream event handler.
 * @param data JSON data as returned from the event stream
 */
function causeRenameHandler(data) {
    var oldNode = fd.graph.getNode(data.causeId);
    if (!oldNode) { return; }
    oldNode.name = data.newName;
    var node = $('#' + data.causeId);
    var children = node.children().detach();
    node.text(data.newName).append(children);
}


/**
 * Moves a node and stores its location, used as a stream event handler
 * @param data JSON data as returned from the event stream
 */
function nodeMoveHandler(data) {
    var nodeToMove = fd.graph.getNode(data.causeId);
    if (!nodeToMove) { return; }
    var intX = parseInt(data.x);
    var intY = parseInt(data.y);
    var nodePos = new $jit.Complex(intX, intY);
    nodeToMove.setPos(nodePos, 'end');
    nodeToMove.data.xCoordinate = intX;
    nodeToMove.data.yCoordinate = intY;

    fd.animate({
        modes: ['linear'],
        transition: $jit.Trans.Elastic.easeOut,
        duration: 900
    });
}


/**
 * Inserts a classification to the frontend, used as a stream event handler
 * @param data JSON data as returned from the event stream
 */
function insertClassificationHandler(data) {
    // Add to the actual data
    arca.classifications[data.id] = {
        id: data.id,
        title: data.name,
        dimension: data.dimension,
        abbreviation: data.abbreviation,
        explanation: data.explanation
    };

    // Add to select elements
    var select = $('select.classificationList');
    select.each(function (i, e) {
        e = $(e);
        if (e.find('option[value="' + data.id + '"]').length != 0) { return; }
        e.append($('<option>').val(data.id).text(data.name));
    });

    if (data.dimension == 'PROCESS_AREA') {
        // Add the tag area if it doesn't exist already
        if ($('#addTagArea-' + data.id).length == 0) {
            $('<div>').attr('id', 'addTagArea-' + data.id).text(data.name)
                .appendTo('#tagAreaLeft').click(addTagArea);
        }
    } else if ($('#addTag-' + data.id).length == 0) {
        $('<div>').attr('id', 'addTag-' + data.id).text(data.name)
            .appendTo('#tagAreaRight').click(addTag);
    }
}


/**
 * Removes a classification from the frontend, used as a stream event handler
 * @param data JSON data as returned from the event stream
 */
function removeClassificationHandler(data) {
    // Remove from the actual data
    delete arca.classifications[data.id];

    // Remove option elements
    $('select.classificationList option[value="' + data.id + '"]').remove();

    // Remove from tag editor
    if (data.dimension == 'PROCESS_AREA') {
        removeTagArea(data.id);
        $('#addTagArea-' + data.id).remove();
    } else {
        $('#addTag-' + data.id).remove();
        $('input[id^=childTags-]').each(function (i, e) {
            $(e).removeTag(data.id);
        });
    }
}


/**
 * Updates a classification's name in all <select> elements, used as a stream event handler
 * @param data JSON data as returned from the event stream
 */
function editClassificationHandler(data) {
    if (!arca.classifications[data.id]) { return; }
    var oldDimension = arca.classifications[data.id].dimension;
    if (oldDimension != data.dimension) {
        // If the dimension is changed, simply remove the old entry and read it under the correct
        // dimension, otherwise we'd have to repeat insertClassificationHandler() a lot here
        removeClassificationHandler({id: data.id, dimension: oldDimension});
        insertClassificationHandler(data);
    } else {
        // Edit the data
        arca.classifications[data.id].title = data.name;
        arca.classifications[data.id].dimension = data.dimension;
        arca.classifications[data.id].abbreviation = data.abbreviation;
        arca.classifications[data.id].explanation = data.explanation;

        // Rename select elements
        $('select.classificationList option[value="' + data.id + '"]').text(data.name);

        // Rename tag editor's left side element
        $('#addTagArea-' + data.id).text(data.name);

        // Rename tag editor's right side element
        $('#addTag-' + data.id).text(data.name);

        // Rename tag editor's active tags
        $('span[id$=_tag_' + data.id + '] span').text(data.name);
    }
}


/**
 * Updates a cause's classification, used as a stream event handler
 * @param data JSON data as returned from the event stream
 */
function causeClassificationHandler(data) {
    var index = findCause(data.causeId);
    if (index === null) { return; }
    arca.graphJson[index].data.classifications = data.classifications;

    // Update the selected node data if it was the modified one
    if (selectedNode && selectedNode.id == data.causeId) {
        selectedNode.data.classifications = data.classifications;
    }

    // Update the node visually
    var node = $('#' + data.causeId);
    if (data.classifications.length > 0) {
        node.addClass('classified');
    } else {
        node.removeClass('classified');
    }
}