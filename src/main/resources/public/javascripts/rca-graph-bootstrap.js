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

(function () {
    "use strict";

    var graphInstance = null;
    var eventCursor = Number(window.arcaGraphEventCursor);
    var eventPollUrl = typeof window.arcaGraphEventUrl === "string" ? window.arcaGraphEventUrl : "";
    var pollInFlight = false;
    var pollStopped = false;
    var pollRetryDelay = 1000;
    var eventHandlers = Object.create(null);
    var normalGraphStatus = "";

    function setStatus(message) {
        var status = document.getElementById("arca-cause-graph-status");
        if (status) {
            status.textContent = message;
        }
    }

    function hasCanvasSupport() {
        var canvas = document.createElement("canvas");
        if (typeof canvas.getContext !== "function") {
            return false;
        }

        try {
            return !!canvas.getContext("2d");
        } catch (error) {
            return false;
        }
    }

    function graphNodesById() {
        var nodes = {};
        (window.arcaGraphBootstrap || []).forEach(function (node) {
            nodes[String(node.id)] = node;
        });
        return nodes;
    }

    function setMutationStatus(message, isError) {
        var status = document.getElementById("arca-graph-mutation-status");
        if (status) {
            status.textContent = message;
            status.setAttribute("role", isError ? "alert" : "status");
        }
    }

    function fillCauseOptions(select, excludeRoot) {
        if (!select) {
            return;
        }
        var selectedValue = select.value;
        while (select.firstChild) {
            select.removeChild(select.firstChild);
        }
        var placeholder = document.createElement("option");
        placeholder.value = "";
        placeholder.textContent = "Choose a cause";
        placeholder.disabled = true;
        placeholder.selected = true;
        select.appendChild(placeholder);

        (window.arcaGraphBootstrap || []).forEach(function (node) {
            if (excludeRoot && node.data && node.data.isRootNode) {
                return;
            }
            var option = document.createElement("option");
            option.value = String(node.id);
            option.textContent = node.name == null ? "" : String(node.name);
            select.appendChild(option);
        });
        if (selectedValue) {
            select.value = selectedValue;
        }
        select.disabled = select.options.length < 2;
    }

    function refreshCauseOptions() {
        if (window.arcaGraphCanInteract !== true) {
            return;
        }
        fillCauseOptions(document.getElementById("arca-add-parent"), false);
        fillCauseOptions(document.getElementById("arca-selected-cause"), false);
        fillCauseOptions(document.getElementById("arca-relation-from"), false);
        fillCauseOptions(document.getElementById("arca-relation-to"), false);

        var relationSelect = document.getElementById("arca-existing-relation");
        if (!relationSelect) {
            return;
        }
        var selectedRelation = relationSelect.value;
        while (relationSelect.firstChild) {
            relationSelect.removeChild(relationSelect.firstChild);
        }
        var nodes = graphNodesById();
        var relationCount = 0;
        (window.arcaGraphBootstrap || []).forEach(function (node) {
            (node.adjacencies || []).forEach(function (adjacency) {
                if (!adjacency.data || (!adjacency.data.$direction && adjacency.data.$type !== "relationArrow")) {
                    return;
                }
                var target = nodes[String(adjacency.nodeTo)];
                var option = document.createElement("option");
                option.value = String(node.id) + ":" + String(adjacency.nodeTo);
                option.textContent = (node.name == null ? String(node.id) : String(node.name)) +
                    " → " + (target && target.name != null ? String(target.name) : String(adjacency.nodeTo));
                relationSelect.appendChild(option);
                relationCount += 1;
            });
        });
        if (selectedRelation) {
            relationSelect.value = selectedRelation;
        }
        relationSelect.disabled = relationCount === 0;
        if (relationCount === 0) {
            var noRelations = document.createElement("option");
            noRelations.value = "";
            noRelations.textContent = "No relations available";
            relationSelect.appendChild(noRelations);
        }
        var selectedCause = document.getElementById("arca-selected-cause");
        if (selectedCause) {
            selectedCause.dispatchEvent(new Event("change", { bubbles: true }));
        }
    }

    function responseErrorMessage(response) {
        return response.text().then(function (body) {
            if (body) {
                try {
                    var error = JSON.parse(body);
                    if (error.detail || error.message) {
                        return String(error.detail || error.message);
                    }
                } catch (ignored) {
                    // Use a concise fallback instead of exposing an HTML error page.
                }
            }
            return "Request failed (" + response.status + ").";
        });
    }

    function initializeInteractions() {
        if (window.arcaGraphCanInteract !== true) {
            return;
        }

        refreshCauseOptions();

        var deleteCause = document.getElementById("arca-delete-cause");
        var selectedCause = document.getElementById("arca-selected-cause");
        var causeSummary = document.getElementById("arca-selected-cause-summary");
        function updateCauseSummary() {
            if (!causeSummary || !selectedCause) {
                return;
            }
            var cause = graphNodesById()[selectedCause.value];
            if (!cause) {
                causeSummary.textContent = "Choose a cause to see its likes.";
                return;
            }
            var count = Number(cause.data && cause.data.likeCount) || 0;
            var liked = cause.data && cause.data.hasUserLiked;
            causeSummary.textContent = "Likes: " + count + (liked ? " · You have liked this cause." : "");
        }
        if (selectedCause) {
            selectedCause.addEventListener("change", updateCauseSummary);
            updateCauseSummary();
        }
        if (deleteCause && selectedCause) {
            deleteCause.addEventListener("click", function () {
                var causeId = selectedCause.value;
                var cause = graphNodesById()[causeId];
                if (!causeId) {
                    setMutationStatus("Choose a cause first.", true);
                    return;
                }
                if (cause && cause.data && cause.data.isRootNode) {
                    setMutationStatus("The root cause cannot be deleted.", true);
                    return;
                }
                var name = cause ? cause.name : "this cause";
                if (window.confirm("Delete “" + String(name) + "”?")) {
                    submitMutation("/CauseController/deleteCause", { causeId: causeId });
                }
            });
        }

        var relationSelect = document.getElementById("arca-existing-relation");

        var csrfToken = document.querySelector('meta[name="csrf-token"]');
        var csrfHeader = document.querySelector('meta[name="csrf-header"]');
        var mutationInProgress = false;
        function submitMutation(url, values) {
            if (mutationInProgress) {
                return;
            }
            if (!csrfToken || !csrfToken.content || !csrfHeader || !csrfHeader.content) {
                setMutationStatus("This page is missing its security token. Reload and try again.", true);
                return;
            }
            mutationInProgress = true;
            setMutationStatus("Saving…", false);
            var headers = { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" };
            headers[csrfHeader.content] = csrfToken.content;
            fetch(url, {
                method: "POST",
                credentials: "same-origin",
                headers: headers,
                body: new URLSearchParams(values).toString()
            }).then(function (response) {
                if (response.redirected) {
                    throw new Error("Your session may have expired. Reload the page and sign in again.");
                }
                if (!response.ok) {
                    return responseErrorMessage(response).then(function (message) {
                        throw new Error(message);
                    });
                }
                setMutationStatus("Saved. Reloading the graph…", false);
                window.setTimeout(function () {
                    window.location.reload();
                }, 250);
            }).catch(function (error) {
                mutationInProgress = false;
                setMutationStatus(error && error.message ? error.message : "The change could not be saved.", true);
            });
        }

        function bindForm(id, handler) {
            var form = document.getElementById(id);
            if (form) {
                form.addEventListener("submit", function (event) {
                    event.preventDefault();
                    handler(new FormData(form));
                });
            }
        }

        bindForm("arca-add-cause-form", function (form) {
            submitMutation("/CauseController/addCause", {
                causeId: form.get("causeId"),
                name: form.get("name"),
                classify: "false"
            });
        });
        bindForm("arca-rename-cause-form", function (form) {
            submitMutation("/causes/" + encodeURIComponent(form.get("causeId")) + "/rename", {
                name: form.get("name")
            });
        });
        bindForm("arca-add-relation-form", function (form) {
            submitMutation("/CauseController/addRelation", {
                fromId: form.get("fromId"),
                toID: form.get("toID")
            });
        });
        bindForm("arca-delete-relation-form", function () {
            if (!relationSelect) {
                setMutationStatus("No relation selector is available.", true);
                return;
            }
            var pair = relationSelect.value.split(":");
            if (pair.length !== 2 || !pair[0] || !pair[1]) {
                setMutationStatus("Choose an existing relation first.", true);
                return;
            }
            submitMutation("/CauseController/deleteRelation", { causeId: pair[0], toId: pair[1] });
        });

        var like = document.getElementById("arca-like-cause");
        if (like) {
            like.addEventListener("click", function () {
                if (selectedCause.value) {
                    submitMutation("/CauseController/like", { causeId: selectedCause.value });
                }
            });
        }
        var dislike = document.getElementById("arca-dislike-cause");
        if (dislike) {
            dislike.addEventListener("click", function () {
                if (selectedCause.value) {
                    submitMutation("/CauseController/dislike", { causeId: selectedCause.value });
                }
            });
        }
    }

    function initializeGraph() {
        var container = document.getElementById("arca-cause-graph-canvas");
        var nodes = window.arcaGraphBootstrap;
        if (!container || !Array.isArray(nodes) || nodes.length === 0) {
            setStatus(nodes && nodes.length === 0
                ? "This case has no causes to visualize."
                : "The graph is unavailable. Use the cause list below.");
            return null;
        }

        if (!hasCanvasSupport() || !window.$jit || !window.$jit.ForceDirected) {
            setStatus("Graph visualization is not supported in this browser. Use the cause list below.");
            return null;
        }

        if (typeof implementEdgeTypes === "function") {
            implementEdgeTypes();
        }

        var width = Math.max(container.clientWidth, 320);
        var height = Math.max(container.clientHeight, 320);
        var graph = new window.$jit.ForceDirected({
            injectInto: container.id,
            width: width,
            height: height,
            Navigation: {
                enable: true,
                panning: "avoid nodes",
                zooming: 1
            },
            Node: {
                overridable: true,
                color: "#83548B",
                dim: 8
            },
            Edge: {
                overridable: true,
                type: "line",
                dim: 15,
                color: "#23A4FF",
                lineWidth: 2
            },
            Label: {
                type: "HTML",
                size: 12,
                style: "bold",
                color: "#333",
                family: "sans-serif"
            },
            Tips: {
                enable: false
            },
            Events: {
                enable: window.arcaGraphCanInteract === true,
                onDragMove: function (node, eventInfo) {
                    if (!node.data || node.data.isRootNode) {
                        return;
                    }
                    var pos = eventInfo.getPos();
                    node.pos.setc(pos.x, pos.y);
                    node.setPos(new window.$jit.Complex(pos.x, pos.y), "end");
                    graph.plot();
                },
                onDragEnd: function (node) {
                    if (!node.data || node.data.isRootNode) {
                        return;
                    }
                    var pos = node.getPos("end");
                    submitGraphMove(node.id, Math.round(pos.x), Math.round(pos.y));
                },
                onTouchMove: function (node, eventInfo, event) {
                    if (window.$jit.util && window.$jit.util.event && window.$jit.util.event.stop) {
                        window.$jit.util.event.stop(event);
                    }
                    this.onDragMove(node, eventInfo, event);
                },
                onTouchEnd: function (node, eventInfo, event) {
                    this.onDragEnd(node, eventInfo, event);
                }
            },
            iterations: 120,
            levelDistance: 100,
            onCreateLabel: function (element, node) {
                element.textContent = node.name == null ? "" : String(node.name);
                element.className = "arca-graph-label";
                element.setAttribute("data-cause-id", String(node.id));
                if (node.data && node.data.isRootNode) {
                    element.classList.add("arca-graph-label-root");
                }
            }
        });

        graph.loadJSON(nodes);
        graph.graph.eachNode(function (node) {
            var x = Number(node.data && node.data.xCoordinate);
            var y = Number(node.data && node.data.yCoordinate);
            node.setPos(new window.$jit.Complex(
                Number.isFinite(x) ? x : 0,
                Number.isFinite(y) ? y : 0
            ), "end");
        });
        graph.plot();
        normalGraphStatus = window.arcaGraphCanInteract === true
            ? "Interactive cause graph. Drag non-root causes to move them; drag the empty canvas to pan and use the mouse wheel to zoom."
            : "Read-only cause graph. Drag the empty canvas to pan and use the mouse wheel to zoom.";
        setStatus(normalGraphStatus);
        container.setAttribute("aria-label", window.arcaGraphCanInteract === true
            ? "Interactive visualization of causes in this case"
            : "Read-only visualization of causes in this case");

        var resizeTimer;
        window.addEventListener("resize", function () {
            window.clearTimeout(resizeTimer);
            resizeTimer = window.setTimeout(function () {
                graph.canvas.resize(
                    Math.max(container.clientWidth, 320),
                    Math.max(container.clientHeight, 320)
                );
                graph.plot();
            }, 120);
        });
        return graph;
    }

    function decodeLegacyText(value) {
        return String(value == null ? "" : value)
            .replace(/&lt;/g, "<")
            .replace(/&gt;/g, ">")
            .replace(/&amp;/g, "&");
    }

    function reloadForResynchronization(message) {
        if (pollStopped) {
            return;
        }
        pollStopped = true;
        setStatus(message || "Live updates are out of date. Reloading the case…");
        window.setTimeout(function () {
            window.location.reload();
        }, 500);
    }

    function updateCauseList(causeId, name, remove) {
        var list = document.getElementById("arca-cause-list");
        var emptyMessage = document.getElementById("arca-no-causes-message");
        if (!list && !remove) {
            list = document.createElement("ul");
            list.id = "arca-cause-list";
            list.className = "arca-cause-list";
            var heading = document.querySelector(".arca-cause-list-heading");
            if (heading && heading.parentNode) {
                heading.parentNode.insertBefore(list, heading.nextSibling);
            } else {
                var canvas = document.getElementById("arca-cause-graph-canvas");
                if (canvas && canvas.parentNode) {
                    canvas.parentNode.appendChild(list);
                }
            }
        }
        if (!list) {
            return;
        }
        var item = Array.prototype.find.call(list.children, function (child) {
            return child.getAttribute("data-cause-id") === String(causeId);
        });
        if (remove) {
            if (item) {
                list.removeChild(item);
            }
        } else {
            if (!item) {
                item = document.createElement("li");
                item.setAttribute("data-cause-id", String(causeId));
                list.appendChild(item);
            }
            item.textContent = name;
        }
        if (emptyMessage) {
            emptyMessage.hidden = list.children.length > 0;
        }
        if (list.children.length === 0) {
            list.hidden = true;
            if (!emptyMessage && list.parentNode) {
                emptyMessage = document.createElement("p");
                emptyMessage.id = "arca-no-causes-message";
                emptyMessage.textContent = "This case has no causes to display.";
                list.parentNode.insertBefore(emptyMessage, list.nextSibling);
            } else if (emptyMessage) {
                emptyMessage.hidden = false;
            }
        } else {
            list.hidden = false;
        }
    }

    function updateGraphLabel(causeId, name) {
        var container = document.getElementById("arca-cause-graph-canvas");
        if (!container) {
            return;
        }
        Array.prototype.forEach.call(container.querySelectorAll(".arca-graph-label"), function (label) {
            if (label.getAttribute("data-cause-id") === String(causeId)) {
                label.textContent = name;
            }
        });
    }

    function renderGraph() {
        if (graphInstance) {
            graphInstance.plot();
        }
    }

    function addCauseEvent(data) {
        var causeId = String(data.causeTo || "");
        var parentId = String(data.causeFrom || "");
        var parent = graphInstance && graphInstance.graph.getNode(parentId);
        if (causeId && graphInstance && graphInstance.graph.hasNode(causeId)) {
            return;
        }
        if (!causeId || !parent) {
            reloadForResynchronization();
            return;
        }
        var offsetX = Number(data.x);
        var offsetY = Number(data.y);
        if (!Number.isFinite(offsetX) || !Number.isFinite(offsetY)) {
            reloadForResynchronization();
            return;
        }
        var parentPosition = parent.getPos("end");
        var absoluteX = Number(data.absoluteX);
        var absoluteY = Number(data.absoluteY);
        var x = Number.isFinite(absoluteX) ? absoluteX : parentPosition.x + offsetX;
        var y = Number.isFinite(absoluteY) ? absoluteY : parentPosition.y + offsetY;
        var node = {
            id: causeId,
            name: decodeLegacyText(data.text),
            data: {
                parent: parentId,
                creatorId: data.creatorId == null ? "" : String(data.creatorId),
                likeCount: 0,
                hasUserLiked: false,
                hasCorrections: false,
                isClassified: false,
                isRootNode: false,
                "$type": "circle",
                "$dim": 1,
                xCoordinate: x,
                yCoordinate: y,
                classifications: []
            },
            adjacencies: []
        };
        window.arcaGraphBootstrap.push(node);
        var parentData = (window.arcaGraphBootstrap || []).find(function (cause) {
            return String(cause.id) === parentId;
        });
        if (parentData) {
            parentData.adjacencies = parentData.adjacencies || [];
            parentData.adjacencies.push({ nodeTo: causeId });
        }
        var graphNode = graphInstance.graph.addNode(node);
        graphInstance.graph.addAdjacence(parent, graphNode);
        graphNode.setPos(new window.$jit.Complex(x, y), "end");
        updateCauseList(causeId, node.name, false);
        refreshCauseOptions();
        renderGraph();
    }

    function deleteCauseEvent(data) {
        var causeId = String(data.causeId || "");
        if (graphInstance) {
            graphInstance.graph.removeNode(causeId);
        } else {
            reloadForResynchronization();
            return;
        }
        window.arcaGraphBootstrap = (window.arcaGraphBootstrap || []).filter(function (node) {
            node.adjacencies = (node.adjacencies || []).filter(function (adjacency) {
                return String(adjacency.nodeTo) !== causeId;
            });
            return String(node.id) !== causeId;
        });
        updateCauseList(causeId, "", true);
        refreshCauseOptions();
        renderGraph();
    }

    function addRelationEvent(data) {
        var fromId = String(data.causeFrom || "");
        var toId = String(data.causeTo || "");
        if (!graphInstance) {
            reloadForResynchronization();
            return;
        }
        var from = graphInstance.graph.getNode(fromId);
        var to = graphInstance.graph.getNode(toId);
        if (!from || !to) {
            reloadForResynchronization();
            return;
        }
        var source = (window.arcaGraphBootstrap || []).find(function (node) {
            return String(node.id) === fromId;
        });
        if (!source) {
            reloadForResynchronization();
            return;
        }
        source.adjacencies = source.adjacencies || [];
        if (source.adjacencies.some(function (adjacency) {
            return String(adjacency.nodeTo) === toId &&
                adjacency.data && adjacency.data.$type === "relationArrow";
        })) {
            return;
        }
        var relationData = {
            "$type": "relationArrow",
            "$direction": [toId, fromId],
            "$dim": 15,
            "$color": "#23A4FF",
            weight: 1
        };
        graphInstance.graph.addAdjacence(to, from, relationData);
        source.adjacencies.push({ nodeTo: toId, data: relationData });
        refreshCauseOptions();
        renderGraph();
    }

    function deleteRelationEvent(data) {
        var fromId = String(data.causeId || "");
        var toId = String(data.toId || "");
        var fromNode = graphInstance && graphInstance.graph.getNode(fromId);
        var toNode = graphInstance && graphInstance.graph.getNode(toId);
        if (graphInstance) {
            graphInstance.graph.removeAdjacence(fromId, toId);
        }
        var sourceData = (window.arcaGraphBootstrap || []).find(function (node) {
            return String(node.id) === fromId;
        });
        var targetData = (window.arcaGraphBootstrap || []).find(function (node) {
            return String(node.id) === toId;
        });
        (window.arcaGraphBootstrap || []).forEach(function (node) {
            node.adjacencies = (node.adjacencies || []).filter(function (adjacency) {
                return !(String(node.id) === fromId && String(adjacency.nodeTo) === toId &&
                    adjacency.data && adjacency.data.$type === "relationArrow");
            });
        });
        if (graphInstance && fromNode && toNode) {
            if (sourceData && sourceData.data && String(sourceData.data.parent) === toId) {
                graphInstance.graph.addAdjacence(toNode, fromNode);
            } else if (targetData && targetData.data && String(targetData.data.parent) === fromId) {
                graphInstance.graph.addAdjacence(fromNode, toNode);
            }
        }
        refreshCauseOptions();
        renderGraph();
    }

    function renameCauseEvent(data) {
        var causeId = String(data.causeId || "");
        var name = decodeLegacyText(data.newName);
        var source = (window.arcaGraphBootstrap || []).find(function (node) {
            return String(node.id) === causeId;
        });
        var node = graphInstance && graphInstance.graph.getNode(causeId);
        if (source) {
            source.name = name;
        }
        if (node) {
            node.name = name;
        }
        updateGraphLabel(causeId, name);
        updateCauseList(causeId, name, false);
        refreshCauseOptions();
        renderGraph();
    }

    function updateCauseLikesEvent(data) {
        var causeId = String(data.causeId || "");
        var count = Number(data.amountOfLikes);
        if (!Number.isFinite(count)) {
            return;
        }
        var node = graphInstance && graphInstance.graph.getNode(causeId);
        if (node) {
            node.data.likeCount = count;
        }
        var source = (window.arcaGraphBootstrap || []).find(function (cause) {
            return String(cause.id) === causeId;
        });
        if (source && source.data) {
            source.data.likeCount = count;
        }
        var selected = document.getElementById("arca-selected-cause");
        var summary = document.getElementById("arca-selected-cause-summary");
        if (selected && summary && selected.value === causeId) {
            summary.textContent = "Likes: " + count +
                (node && node.data.hasUserLiked ? " · You have liked this cause." : "");
        }
    }

    function moveCauseEvent(data) {
        var causeId = String(data.causeId || "");
        var x = Number(data.x);
        var y = Number(data.y);
        var node = graphInstance && graphInstance.graph.getNode(causeId);
        if (!node || !Number.isFinite(x) || !Number.isFinite(y)) {
            return;
        }
        node.data.xCoordinate = x;
        node.data.yCoordinate = y;
        var source = (window.arcaGraphBootstrap || []).find(function (cause) {
            return String(cause.id) === causeId;
        });
        if (source && source.data) {
            source.data.xCoordinate = x;
            source.data.yCoordinate = y;
        }
        node.setPos(new window.$jit.Complex(x, y), "end");
        renderGraph();
    }

    function applyCaseEvent(event) {
        var data = event.data;
        if (!data || typeof data.type !== "string") {
            throw new Error("Invalid event payload");
        }
        var handler = eventHandlers[data.type];
        if (handler) {
            handler(data);
        }
    }

    function initializeEventHandlers() {
        eventHandlers.addcauseevent = addCauseEvent;
        eventHandlers.deletecauseevent = deleteCauseEvent;
        eventHandlers.addrelationevent = addRelationEvent;
        eventHandlers.deleterelationevent = deleteRelationEvent;
        eventHandlers.causeRenameEvent = renameCauseEvent;
        eventHandlers.amountOfLikesEvent = updateCauseLikesEvent;
        eventHandlers.nodemovedevent = moveCauseEvent;
        eventHandlers.addcorrectionevent = function (data) {
            var causeId = String(data.correctionTo || "");
            var node = graphInstance && graphInstance.graph.getNode(causeId);
            var source = (window.arcaGraphBootstrap || []).find(function (cause) {
                return String(cause.id) === causeId;
            });
            if (node) {
                node.data.hasCorrections = true;
            }
            if (source && source.data) {
                source.data.hasCorrections = true;
            }
        };
        eventHandlers.causeclassificationevent = function (data) {
            var causeId = String(data.causeId || "");
            var node = graphInstance && graphInstance.graph.getNode(causeId);
            var source = (window.arcaGraphBootstrap || []).find(function (cause) {
                return String(cause.id) === causeId;
            });
            if (Array.isArray(data.classifications)) {
                if (node) {
                    node.data.classifications = data.classifications;
                    node.data.isClassified = data.classifications.length > 0;
                }
                if (source && source.data) {
                    source.data.classifications = data.classifications;
                    source.data.isClassified = data.classifications.length > 0;
                }
            }
        };
        eventHandlers.addclassificationevent = function () {};
        eventHandlers.editclassificationevent = function () {};
        eventHandlers.removeclassificationevent = function () {};
    }

    function schedulePoll(delay) {
        if (!pollStopped) {
            window.setTimeout(pollCaseEvents, delay);
        }
    }

    function processEvents(events) {
        if (!Array.isArray(events)) {
            reloadForResynchronization("The live event response was invalid. Reloading the case…");
            return 0;
        }
        var ordered = events.slice().sort(function (first, second) {
            return Number(first && first.id) - Number(second && second.id);
        });
        var processed = 0;
        for (var index = 0; index < ordered.length; index += 1) {
            if (pollStopped) {
                break;
            }
            var event = ordered[index];
            var id = Number(event && event.id);
            if (!Number.isSafeInteger(id) || id < 1 || !event.data || typeof event.data !== "object") {
                reloadForResynchronization("The live event sequence was invalid. Reloading the case…");
                break;
            }
            if (id <= eventCursor) {
                continue;
            }
            if (id !== eventCursor + 1) {
                reloadForResynchronization("A live update was missed. Reloading the case…");
                break;
            }
            try {
                applyCaseEvent(event);
            } catch (error) {
                reloadForResynchronization("A live graph update could not be applied. Reloading the case…");
                break;
            }
            eventCursor = id;
            window.arcaGraphEventCursor = id;
            processed += 1;
        }
        return processed;
    }

    function pollCaseEvents() {
        if (pollStopped || pollInFlight || !eventPollUrl || !Number.isSafeInteger(eventCursor) || eventCursor < 0) {
            return;
        }
        pollInFlight = true;
        fetch(eventPollUrl + encodeURIComponent(String(eventCursor)), {
            method: "GET",
            credentials: "same-origin",
            cache: "no-store",
            headers: { "Accept": "application/json" }
        }).then(function (response) {
            if (response.status === 410) {
                reloadForResynchronization("Live event history expired. Reloading the case to resynchronize…");
                return null;
            }
            if (response.status === 401 || response.status === 403) {
                pollStopped = true;
                setStatus("Live updates are unavailable because case access changed. Reload the page to check access.");
                return null;
            }
            if (!response.ok) {
                if (response.status >= 400 && response.status < 500 && response.status !== 408 && response.status !== 429) {
                    pollStopped = true;
                    setStatus("Live updates stopped because the event endpoint rejected this page. Reload to resynchronize.");
                    return null;
                }
                throw new Error("Event polling failed (" + response.status + ").");
            }
            return response.json();
        }).then(function (events) {
            if (events === null || pollStopped) {
                return;
            }
            var processed = processEvents(events);
            if (pollStopped) {
                return;
            }
            pollRetryDelay = 1000;
            if (normalGraphStatus) {
                setStatus(normalGraphStatus);
            }
            schedulePoll(processed === 0 ? 1000 : 100);
        }).catch(function () {
            if (pollStopped) {
                return;
            }
            setStatus("Live updates are temporarily unavailable. Retrying shortly…");
            schedulePoll(pollRetryDelay);
            pollRetryDelay = Math.min(pollRetryDelay * 2, 30000);
        }).finally(function () {
            pollInFlight = false;
        });
    }

    function submitGraphMove(causeId, x, y) {
        if (window.arcaGraphCanInteract !== true) {
            return;
        }
        var csrfToken = document.querySelector('meta[name="csrf-token"]');
        var csrfHeader = document.querySelector('meta[name="csrf-header"]');
        if (!csrfToken || !csrfToken.content || !csrfHeader || !csrfHeader.content) {
            setStatus("The moved cause could not be saved because the security token is missing.");
            return;
        }
        var headers = { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" };
        headers[csrfHeader.content] = csrfToken.content;
        fetch("/CauseController/nodeMoved", {
            method: "POST",
            credentials: "same-origin",
            headers: headers,
            body: new URLSearchParams({ causeId: causeId, x: x, y: y }).toString()
        }).then(function (response) {
            if (response.redirected) {
                throw new Error("Your session may have expired. Reload the page and sign in again.");
            }
            if (!response.ok) {
                return responseErrorMessage(response).then(function (message) {
                    throw new Error(message);
                });
            }
            setStatus("Cause position saved.");
        }).catch(function (error) {
            setStatus(error && error.message ? error.message : "The cause position could not be saved.");
        });
    }

    function initialize() {
        initializeInteractions();
        graphInstance = initializeGraph();
        initializeEventHandlers();
        pollCaseEvents();
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", initialize);
    } else {
        initialize();
    }
}());
