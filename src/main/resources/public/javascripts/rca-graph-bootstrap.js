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
        select.disabled = select.options.length < 2;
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

        var nodes = graphNodesById();
        fillCauseOptions(document.getElementById("arca-add-parent"), false);
        fillCauseOptions(document.getElementById("arca-selected-cause"), false);
        fillCauseOptions(document.getElementById("arca-relation-from"), false);
        fillCauseOptions(document.getElementById("arca-relation-to"), false);
        fillCauseOptions(document.getElementById("arca-existing-relation"), false);

        var deleteCause = document.getElementById("arca-delete-cause");
        var selectedCause = document.getElementById("arca-selected-cause");
        var causeSummary = document.getElementById("arca-selected-cause-summary");
        function updateCauseSummary() {
            if (!causeSummary || !selectedCause) {
                return;
            }
            var cause = nodes[selectedCause.value];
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
                var cause = nodes[causeId];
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
        var relationCount = 0;
        if (relationSelect) {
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
            relationSelect.disabled = relationCount === 0;
            if (relationCount === 0) {
                var noRelations = document.createElement("option");
                noRelations.value = "";
                noRelations.textContent = "No relations available";
                relationSelect.appendChild(noRelations);
            }
        }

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
            return;
        }

        if (!hasCanvasSupport() || !window.$jit || !window.$jit.ForceDirected) {
            setStatus("Graph visualization is not supported in this browser. Use the cause list below.");
            return;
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
        setStatus(window.arcaGraphCanInteract === true
            ? "Interactive cause graph. Drag non-root causes to move them; drag the empty canvas to pan and use the mouse wheel to zoom."
            : "Read-only cause graph. Drag the empty canvas to pan and use the mouse wheel to zoom.");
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
        initializeGraph();
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", initialize);
    } else {
        initialize();
    }
}());
