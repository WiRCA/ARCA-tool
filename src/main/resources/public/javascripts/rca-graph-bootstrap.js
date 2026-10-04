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
                enable: false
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
        graph.compute("end");
        graph.plot();
        setStatus("Read-only cause graph. Drag the empty canvas to pan and use the mouse wheel to zoom.");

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

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", initializeGraph);
    } else {
        initializeGraph();
    }
}());
