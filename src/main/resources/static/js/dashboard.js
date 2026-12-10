const chartCanvas = document.getElementById("prChart");
let performanceChart;
let analysisChart;

const dashboardView = document.getElementById("dashboard-view");
const analysisView = document.getElementById("analysis-section");
const headerSiteSelector = document.querySelector(".site-switcher select");
const analysisNavLinks = Array.from(document.querySelectorAll(".main-nav [data-view]"));
const analysisSiteName = document.getElementById("analysisSiteName");
const analysisStatus = document.getElementById("analysisStatus");
let analysisRequestSequence = 0;
const cleaningCrewCostInput = document.getElementById("cleaningCrewCost");
const cleaningRecommendation = document.getElementById("cleaningRecommendation");
let cleaningOptimizerSnapshot = null;
const energyRateInrPerKwh = 7.5;
const cleaningHighRoiPaybackDays = 30;

function getChartSeries(canvas) {
    const timestamps = (canvas.dataset.dates || "").split("|").filter(Boolean);
    const dateFormatter = new Intl.DateTimeFormat("en-US", {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
        hourCycle: "h23"
    });
    const dateOnlyFormatter = new Intl.DateTimeFormat("en-US", {
        month: "short",
        day: "numeric"
    });

    return {
        labels: timestamps.map((timestamp) => {
            const hasCaptureTime = timestamp.includes("T");
            let date;
            if (hasCaptureTime) {
                date = new Date(timestamp);
            } else {
                const [year, month, day] = timestamp.split("-").map(Number);
                date = new Date(year, month - 1, day);
            }
            if (Number.isNaN(date.getTime())) {
                return timestamp;
            }
            return hasCaptureTime ? dateFormatter.format(date) : dateOnlyFormatter.format(date);
        }),
        performanceRatios: (canvas.dataset.prs || "")
            .split("|")
            .filter(Boolean)
            .map(Number)
    };
}

if (chartCanvas && window.Chart) {
    const { labels, performanceRatios } = getChartSeries(chartCanvas);

    const targetLineLabel = {
        id: "targetLineLabel",
        afterDatasetsDraw(chart) {
            const yPosition = chart.scales.y.getPixelForValue(75);
            const context = chart.ctx;

            context.save();
            context.fillStyle = "#b45353";
            context.font = "600 11px Inter, Segoe UI, sans-serif";
            context.textAlign = "right";
            context.fillText("75% Target", chart.chartArea.right - 2, yPosition - 7);
            context.restore();
        }
    };

    performanceChart = new Chart(chartCanvas, {
        type: "line",
        data: {
            labels,
            datasets: [
                {
                    label: "Daily PR",
                    data: performanceRatios,
                    borderColor: "#2563eb",
                    borderWidth: 2.5,
                    backgroundColor(context) {
                        const chart = context.chart;
                        if (!chart.chartArea) {
                            return "rgba(37, 99, 235, 0.12)";
                        }

                        const gradient = chart.ctx.createLinearGradient(
                            0,
                            chart.chartArea.top,
                            0,
                            chart.chartArea.bottom
                        );
                        gradient.addColorStop(0, "rgba(37, 99, 235, 0.22)");
                        gradient.addColorStop(1, "rgba(37, 99, 235, 0.015)");
                        return gradient;
                    },
                    fill: true,
                    tension: 0.35,
                    pointRadius: 3,
                    pointHoverRadius: 5,
                    pointBackgroundColor: "#2563eb",
                    pointBorderColor: "#ffffff",
                    pointBorderWidth: 1.5
                },
                {
                    label: "75% Target",
                    data: labels.map(() => 75),
                    borderColor: "#cf6464",
                    borderWidth: 1.5,
                    borderDash: [6, 5],
                    pointRadius: 0,
                    pointHoverRadius: 0,
                    fill: false
                }
            ]
        },
        plugins: [targetLineLabel],
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: {
                intersect: false,
                mode: "index"
            },
            layout: {
                padding: {
                    right: 3,
                    top: 4
                }
            },
            plugins: {
                legend: {
                    display: false
                },
                tooltip: {
                    filter(item) {
                        return item.datasetIndex === 0;
                    },
                    backgroundColor: "#1e293b",
                    titleColor: "#ffffff",
                    bodyColor: "#f8fafc",
                    borderColor: "rgba(255, 255, 255, 0.08)",
                    borderWidth: 1,
                    padding: 10,
                    displayColors: true,
                    callbacks: {
                        title(items) {
                            return items.length ? items[0].label : "";
                        },
                        label(item) {
                            return `Daily PR: ${Number(item.raw).toFixed(1)}%`;
                        },
                        afterBody() {
                            return "Threshold: 75.0%";
                        }
                    }
                }
            },
            scales: {
                x: {
                    grid: {
                        display: false
                    },
                    border: {
                        display: false
                    },
                    ticks: {
                        color: "#475569",
                        maxRotation: 0,
                        autoSkip: true,
                        maxTicksLimit: 8,
                        font: {
                            size: 10
                        }
                    }
                },
                y: {
                    beginAtZero: false,
                    suggestedMin: 40,
                    suggestedMax: 100,
                    grace: "10%",
                    border: {
                        display: false
                    },
                    grid: {
                        color: "#e8edf3",
                        drawTicks: false
                    },
                    ticks: {
                        stepSize: 10,
                        padding: 8,
                        color: "#475569",
                        font: {
                            size: 10
                        },
                        callback(value) {
                            return `${value}%`;
                        }
                    }
                }
            }
        }
    });
}

function formatAnalysisNumber(value, fractionDigits) {
    return new Intl.NumberFormat("en-IN", {
        minimumFractionDigits: fractionDigits,
        maximumFractionDigits: fractionDigits
    }).format(value);
}

function updateCleaningOptimizer(snapshot) {
    cleaningOptimizerSnapshot = snapshot;
    const dailyEnergyLoss = document.getElementById("cleaningDailyEnergyLoss");
    const dailyRevenueLoss = document.getElementById("cleaningDailyRevenueLoss");
    const paybackPeriod = document.getElementById("cleaningPaybackPeriod");
    const note = document.getElementById("cleaningOptimizerNote");
    const rawCrewCost = cleaningCrewCostInput.value.trim();
    const crewCost = Number(rawCrewCost);
    const currentPr = snapshot.currentPerformanceRatio === null
        || snapshot.currentPerformanceRatio === undefined
        ? NaN
        : Number(snapshot.currentPerformanceRatio);
    const averageExpectedEnergy = Number(snapshot.averageExpectedEnergyKwhPerDay);

    if (rawCrewCost === "" || !Number.isFinite(crewCost) || crewCost < 0) {
        dailyEnergyLoss.textContent = "—";
        dailyRevenueLoss.textContent = "—";
        paybackPeriod.textContent = "—";
        cleaningRecommendation.textContent = "Enter a valid crew cost";
        cleaningRecommendation.className = "cleaning-recommendation cleaning-recommendation-wait";
        return;
    }

    if (!Number.isFinite(currentPr) || !Number.isFinite(averageExpectedEnergy) || averageExpectedEnergy <= 0) {
        dailyEnergyLoss.textContent = "Insufficient data";
        dailyRevenueLoss.textContent = "Insufficient data";
        paybackPeriod.textContent = "Insufficient data";
        cleaningRecommendation.textContent = "Insufficient site data";
        cleaningRecommendation.className = "cleaning-recommendation cleaning-recommendation-wait";
        note.textContent = "Add recent readings to estimate daily loss. Rain forecast is unavailable.";
        return;
    }

    const prDeficit = Math.max(0, 82 - currentPr) / 100;
    const estimatedDailyEnergyLoss = averageExpectedEnergy * prDeficit;
    const estimatedDailyRevenueLoss = estimatedDailyEnergyLoss * energyRateInrPerKwh;
    const paybackDays = estimatedDailyRevenueLoss > 0 ? crewCost / estimatedDailyRevenueLoss : Infinity;
    const highRoi = paybackDays <= cleaningHighRoiPaybackDays;

    dailyEnergyLoss.textContent = `${formatAnalysisNumber(estimatedDailyEnergyLoss, 2)} kWh/day`;
    dailyRevenueLoss.textContent = `₹${formatAnalysisNumber(estimatedDailyRevenueLoss, 2)} / day`;
    paybackPeriod.textContent = Number.isFinite(paybackDays)
        ? `${formatAnalysisNumber(paybackDays, 1)} days`
        : "No payback at current PR";
    cleaningRecommendation.textContent = highRoi
        ? "WASH NOW — High ROI"
        : "WAIT — Low Loss";
    cleaningRecommendation.className = `cleaning-recommendation ${
        highRoi ? "cleaning-recommendation-wash" : "cleaning-recommendation-wait"
    }`;
    note.textContent = `Based on ${formatAnalysisNumber(currentPr, 1)}% current PR vs. 82% baseline, recent expected output, and ₹7.50/kWh. High ROI means payback within ${cleaningHighRoiPaybackDays} days. Rain forecast is unavailable; WAIT is based on low projected ROI, not live weather data.`;
}

if (cleaningCrewCostInput) {
    cleaningCrewCostInput.addEventListener("input", () => {
        if (cleaningOptimizerSnapshot) {
            updateCleaningOptimizer(cleaningOptimizerSnapshot);
        }
    });
}

function updateEnergyComparisonChart(dailyEnergy) {
    const canvas = document.getElementById("energyComparisonChart");
    if (!canvas || !window.Chart) {
        throw new Error("The energy comparison chart is unavailable");
    }

    const dateFormatter = new Intl.DateTimeFormat("en-IN", { month: "short", day: "numeric" });
    const labels = dailyEnergy.map((point) =>
        dateFormatter.format(new Date(`${point.date}T00:00:00`))
    );
    const datasets = [
        {
            label: "Actual Energy Generated (kWh)",
            data: dailyEnergy.map((point) => point.actualEnergyKwh),
            backgroundColor: "rgba(37, 99, 235, 0.78)",
            borderColor: "#2563eb",
            borderWidth: 1,
            borderRadius: 4
        },
        {
            label: "Weather-Normalized Expected Energy (kWh)",
            data: dailyEnergy.map((point) => point.expectedEnergyKwh),
            backgroundColor: "rgba(148, 163, 184, 0.72)",
            borderColor: "#64748b",
            borderWidth: 1,
            borderRadius: 4
        }
    ];

    if (!analysisChart) {
        analysisChart = new Chart(canvas, {
            type: "bar",
            data: { labels, datasets },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                interaction: { intersect: false, mode: "index" },
                plugins: {
                    legend: { position: "bottom" },
                    tooltip: {
                        callbacks: {
                            label(item) {
                                return `${item.dataset.label}: ${Number(item.raw).toFixed(1)} kWh`;
                            }
                        }
                    }
                },
                scales: {
                    x: {
                        grid: { display: false }
                    },
                    y: {
                        beginAtZero: true,
                        title: { display: true, text: "Energy (kWh)" }
                    }
                }
            }
        });
    } else {
        analysisChart.data.labels = labels;
        analysisChart.data.datasets = datasets;
        analysisChart.update();
    }

    requestAnimationFrame(() => analysisChart.resize());
}

async function loadSiteAnalysis() {
    const requestSequence = ++analysisRequestSequence;
    const selectedSite = headerSiteSelector && headerSiteSelector.selectedOptions[0];
    if (!selectedSite) {
        analysisStatus.textContent = "Select a solar site to view its analysis.";
        return;
    }

    const siteId = selectedSite.value;
    analysisSiteName.textContent = selectedSite.textContent.trim();
    analysisStatus.textContent = "Loading the last seven days of analysis...";

    try {
        const response = await fetch(`/api/analysis?siteId=${encodeURIComponent(siteId)}`);
        if (!response.ok) {
            throw new Error(`Analysis request failed (${response.status})`);
        }

        const snapshot = await response.json();
        if (requestSequence !== analysisRequestSequence || analysisView.hidden) {
            return;
        }

        document.getElementById("analysisEnergyLost").textContent =
            `${formatAnalysisNumber(snapshot.estimatedEnergyLostKwh, 1)} kWh`;
        document.getElementById("analysisFinancialLoss").textContent =
            `₹${formatAnalysisNumber(Number(snapshot.estimatedFinancialLossInr), 2)}`;
        document.getElementById("analysisDegradationRate").textContent =
            snapshot.soilingDegradationRatePercentPerDay === null
                ? "Insufficient data"
                : `${formatAnalysisNumber(snapshot.soilingDegradationRatePercentPerDay, 2)}%`;
        updateCleaningOptimizer(snapshot);
        updateEnergyComparisonChart(snapshot.dailyEnergy);
        analysisStatus.textContent =
            `Showing ${snapshot.fromDate} to ${snapshot.toDate}. Lost energy is measured against the 75% PR target.`;
    } catch (error) {
        if (requestSequence !== analysisRequestSequence) {
            return;
        }
        console.error("Could not load site analysis.", error);
        const detail = error instanceof Error ? error.message : String(error);
        analysisStatus.textContent = `Analysis unavailable: ${detail}`;
    }
}

function activateNavigationView(link) {
    const selectedView = link.dataset.view;
    const isAnalysisView = selectedView === "analysis";
    dashboardView.hidden = isAnalysisView;
    analysisView.hidden = !isAnalysisView;

    analysisNavLinks.forEach((navLink) => {
        const isActive = navLink === link;
        navLink.classList.toggle("active", isActive);
        if (isActive) {
            navLink.setAttribute("aria-current", "page");
        } else {
            navLink.removeAttribute("aria-current");
        }
    });

    if (isAnalysisView) {
        analysisView.scrollIntoView({ block: "start" });
        loadSiteAnalysis();
    } else if (selectedView === "alerts") {
        analysisRequestSequence++;
        document.getElementById("alerts-section").scrollIntoView({ block: "start" });
    } else {
        analysisRequestSequence++;
        dashboardView.scrollIntoView({ block: "start" });
    }
}

analysisNavLinks.forEach((link) => {
    link.addEventListener("click", (event) => {
        event.preventDefault();
        activateNavigationView(link);
    });
});

headerSiteSelector.addEventListener("change", () => {
    switchSelectedSite(headerSiteSelector.value);
});

const searchInput = document.getElementById("searchInput");
const emptySearch = document.getElementById("emptySearch");
const readingPagination = document.getElementById("readingPagination");
const previousPageButton = document.getElementById("previousPage");
const nextPageButton = document.getElementById("nextPage");
const pageIndicator = document.getElementById("pageIndicator");
const readingFilterButtons = Array.from(document.querySelectorAll("[data-reading-filter]"));
const readingsPerPage = 10;
let currentReadingPage = 1;
let activeReadingFilter = "all";

function formatReadingTimestamps(root) {
    root.querySelectorAll(".reading-timestamp").forEach((cell) => {
        const dateText = cell.textContent.trim();
        const timestamp = cell.dataset.timestamp;
        if (!timestamp) {
            return;
        }
        const normalizedTimestamp = timestamp.replace(/(\.\d{3})\d+$/, "$1");
        const date = new Date(normalizedTimestamp);

        if (Number.isNaN(date.getTime())) {
            console.error(`Invalid reading timestamp: ${timestamp}`);
            return;
        }

        const pad = (value) => String(value).padStart(2, "0");
        cell.textContent = `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
            + `${pad(date.getHours())}:${pad(date.getMinutes())}`;
    });
}

function updateReadingTable() {
    const readingRows = Array.from(document.querySelectorAll("#readingsTable tbody tr"));
    const searchTerm = searchInput ? searchInput.value.trim().toLocaleLowerCase() : "";
    const matchingRows = readingRows.filter((row) => {
        const matchesSearch = row.textContent.toLocaleLowerCase().includes(searchTerm);
        const performanceRatio = Number(row.dataset.performanceRatio);
        const matchesFilter = activeReadingFilter === "all"
            || (activeReadingFilter === "low" && performanceRatio < 75)
            || (activeReadingFilter === "optimal" && performanceRatio >= 75);
        return matchesSearch && matchesFilter;
    });
    const pageCount = Math.max(1, Math.ceil(matchingRows.length / readingsPerPage));
    currentReadingPage = Math.min(currentReadingPage, pageCount);

    const firstRowIndex = (currentReadingPage - 1) * readingsPerPage;
    const visibleRows = new Set(matchingRows.slice(firstRowIndex, firstRowIndex + readingsPerPage));
    readingRows.forEach((row) => {
        row.hidden = !visibleRows.has(row);
    });

    emptySearch.hidden = matchingRows.length !== 0 || readingRows.length === 0;
    readingPagination.hidden = matchingRows.length <= readingsPerPage;
    pageIndicator.textContent = `Page ${currentReadingPage} of ${pageCount} | ${matchingRows.length} readings`;
    previousPageButton.disabled = currentReadingPage <= 1;
    nextPageButton.disabled = currentReadingPage >= pageCount;

    readingFilterButtons.forEach((button) => {
        const isActive = button.dataset.readingFilter === activeReadingFilter;
        button.classList.toggle("active", isActive);
        button.setAttribute("aria-pressed", String(isActive));
    });
}

if (searchInput) {
    searchInput.addEventListener("input", () => {
        currentReadingPage = 1;
        updateReadingTable();
    });
}

readingFilterButtons.forEach((button) => {
    button.addEventListener("click", () => {
        activeReadingFilter = button.dataset.readingFilter;
        currentReadingPage = 1;
        updateReadingTable();
    });
});

previousPageButton.addEventListener("click", () => {
    currentReadingPage -= 1;
    updateReadingTable();
});

nextPageButton.addEventListener("click", () => {
    currentReadingPage += 1;
    updateReadingTable();
});

formatReadingTimestamps(document);
updateReadingTable();

function refreshReadingTable(tableBody) {
    formatReadingTimestamps(tableBody);
    currentReadingPage = 1;
    updateReadingTable();
}

async function refreshDashboardData() {
    const selectedSiteId = headerSiteSelector.value;
    const dashboardUrl = selectedSiteId ? `/?siteId=${encodeURIComponent(selectedSiteId)}` : "/";
    const response = await fetch(dashboardUrl, { headers: { Accept: "text/html" } });
    if (!response.ok) {
        throw new Error(`Dashboard refresh failed (${response.status})`);
    }

    const page = new DOMParser().parseFromString(await response.text(), "text/html");
    const updatedKpis = page.querySelector(".kpi-grid");
    const updatedChartCanvas = page.querySelector("#prChart");
    const updatedTableBody = page.querySelector("#readingsTable tbody");
    const currentKpis = document.querySelector(".kpi-grid");
    const currentTableBody = document.querySelector("#readingsTable tbody");

    if (!updatedKpis || !updatedChartCanvas || !updatedTableBody || !currentKpis || !currentTableBody
        || !performanceChart) {
        throw new Error("Dashboard refresh response is missing required content");
    }

    currentKpis.replaceWith(updatedKpis);
    currentTableBody.replaceChildren(
        ...Array.from(updatedTableBody.children, (row) => row.cloneNode(true))
    );
    if (headerSiteSelector.value) {
        document.getElementById("readingSite").value = headerSiteSelector.value;
    }

    const { labels, performanceRatios } = getChartSeries(updatedChartCanvas);
    performanceChart.data.labels = labels;
    performanceChart.data.datasets[0].data = performanceRatios;
    performanceChart.data.datasets[1].data = labels.map(() => 75);
    performanceChart.update();
    refreshReadingTable(currentTableBody);
    renderRooftopHeatmap();
    updateCopilotContextSummary();
    if (!analysisView.hidden) {
        await loadSiteAnalysis();
    }
}

let selectedDashboardSiteId = headerSiteSelector.value;

async function switchSelectedSite(siteId) {
    if (!siteId) {
        showAlertToast("Select a solar site before switching the dashboard.");
        return false;
    }

    if (siteId === selectedDashboardSiteId) {
        return true;
    }

    const previousSiteId = selectedDashboardSiteId;
    headerSiteSelector.value = siteId;

    try {
        await refreshDashboardData();
        selectedDashboardSiteId = siteId;
        window.history.replaceState(null, "", `/?siteId=${encodeURIComponent(siteId)}`);
        return true;
    } catch (error) {
        headerSiteSelector.value = previousSiteId;
        console.error("Could not switch the selected solar site.", error);
        const detail = error instanceof Error ? error.message : String(error);
        showAlertToast(`Could not switch site: ${detail}`);
        return false;
    }
}

const alertToast = document.getElementById("alertToast");
let alertToastTimeout;

function showAlertToast(message) {
    alertToast.textContent = message;
    alertToast.setAttribute("aria-hidden", "false");
    alertToast.classList.add("is-visible");
    window.clearTimeout(alertToastTimeout);
    alertToastTimeout = window.setTimeout(() => {
        alertToast.classList.remove("is-visible");
        alertToast.setAttribute("aria-hidden", "true");
    }, 4000);
}

async function resolveAlert(button) {
    const alertId = button.dataset.alertResolve;
    if (!alertId) {
        showAlertToast("Could not resolve alert: missing alert ID.");
        return;
    }

    button.disabled = true;
    try {
        const response = await fetch(`/api/alerts/${encodeURIComponent(alertId)}/resolve`, {
            method: "POST"
        });
        if (!response.ok) {
            throw new Error(`Alert resolution failed (${response.status})`);
        }
    } catch (error) {
        console.error("Could not resolve alert.", error);
        const detail = error instanceof Error ? error.message : String(error);
        showAlertToast(`Could not resolve alert: ${detail}`);
        button.disabled = false;
        return;
    }

    let refreshFailed = false;
    try {
        await refreshDashboardData();
    } catch (error) {
        console.error("Alert was resolved, but the dashboard could not refresh.", error);
        refreshFailed = true;
    }

    const message = refreshFailed
        ? "Cleaning logged — PR recovery tracking active. Dashboard refresh failed; reload to sync."
        : "Cleaning logged — PR recovery tracking active";
    showAlertToast(message);
}

document.addEventListener("click", (event) => {
    const button = event.target instanceof Element
        ? event.target.closest("button[data-alert-resolve]")
        : null;
    if (button instanceof HTMLButtonElement) {
        resolveAlert(button);
    }
});

const simulatorButtons = Array.from(document.querySelectorAll("[data-simulator-preset]"));
const simulatorStatus = document.getElementById("simulatorStatus");
const iotSimulatorToggle = document.getElementById("iotSimulatorToggle");
const iotSimulatorPanel = document.getElementById("iotSimulatorPanel");
const telemetryStreamEntries = document.getElementById("telemetryStreamEntries");
const copyTelemetryJsonButton = document.getElementById("copyTelemetryJson");
const telemetryCopyStatus = document.getElementById("telemetryCopyStatus");
let latestTelemetryPacket = null;
const maxTelemetryStreamEntries = 40;
const telemetryPresets = {
    clear: { irradiance: [5.5, 6.2], performanceRatio: [0.82, 0.91] },
    cloudy: { irradiance: [2.0, 3.5], performanceRatio: [0.80, 0.89] },
    dust: { irradiance: [5.0, 6.0], performanceRatio: [0.55, 0.72] }
};

function randomBetween([minimum, maximum]) {
    return minimum + Math.random() * (maximum - minimum);
}

function setSimulatorStatus(message) {
    if (simulatorStatus) {
        simulatorStatus.textContent = message;
    }
}

function appendTelemetryStreamEntry(packet, httpStatus) {
    latestTelemetryPacket = { ...packet };
    copyTelemetryJsonButton.disabled = false;
    telemetryCopyStatus.textContent = "";

    const emptyState = telemetryStreamEntries.querySelector(".telemetry-stream-empty");
    if (emptyState) {
        emptyState.remove();
    }

    const entry = document.createElement("article");
    entry.className = "telemetry-log-entry";

    const meta = document.createElement("div");
    meta.className = "telemetry-log-meta";

    const timestamp = document.createElement("time");
    timestamp.dateTime = packet.timestamp;
    timestamp.textContent = packet.timestamp;

    const status = document.createElement("span");
    status.className = httpStatus.status === 201
        ? "telemetry-http-status telemetry-http-status-success"
        : httpStatus.status === "DATABASE"
            ? "telemetry-http-status telemetry-http-status-database"
            : "telemetry-http-status telemetry-http-status-error";
    status.textContent = Number.isInteger(httpStatus.status)
        ? `HTTP ${httpStatus.status}${httpStatus.statusText ? ` ${httpStatus.statusText}` : ""}`
        : httpStatus.status;
    meta.append(timestamp, status);

    const json = document.createElement("pre");
    json.textContent = JSON.stringify(packet, null, 2);

    const responseLabel = document.createElement("span");
    responseLabel.className = "telemetry-response-label";
    responseLabel.textContent = "Spring Boot response";

    const responseBody = document.createElement("pre");
    responseBody.className = "telemetry-response-body";
    responseBody.textContent = httpStatus.body === null || httpStatus.body === undefined
        ? "(empty response)"
        : typeof httpStatus.body === "string"
            ? httpStatus.body
            : JSON.stringify(httpStatus.body, null, 2);
    entry.append(meta, json, responseLabel, responseBody);
    telemetryStreamEntries.append(entry);

    while (telemetryStreamEntries.children.length > maxTelemetryStreamEntries) {
        telemetryStreamEntries.firstElementChild.remove();
    }
    telemetryStreamEntries.scrollTop = telemetryStreamEntries.scrollHeight;
}

function initializeTelemetryStream() {
    const initialData = document.getElementById("initialTelemetryData");
    if (!initialData) {
        return;
    }

    const packet = {
        timestamp: initialData.dataset.timestamp,
        siteId: Number(initialData.dataset.siteId),
        esp32Node: initialData.dataset.esp32Node,
        energyKwh: Number(initialData.dataset.energyKwh),
        irradiance: Number(initialData.dataset.irradiance),
        calculatedPr: Number(initialData.dataset.calculatedPr),
        status: initialData.dataset.status
    };
    appendTelemetryStreamEntry(packet, {
        status: "DATABASE",
        statusText: "Latest stored reading",
        body: {
            source: "database",
            message: "Loaded on page start; no HTTP request was made.",
            esp32Node: "Not stored on historical readings."
        }
    });
}

if (iotSimulatorToggle && iotSimulatorPanel) {
    iotSimulatorToggle.addEventListener("click", () => {
        const isOpening = iotSimulatorPanel.hidden;
        iotSimulatorPanel.hidden = !isOpening;
        iotSimulatorToggle.setAttribute("aria-expanded", String(isOpening));
    });
}

initializeTelemetryStream();

if (copyTelemetryJsonButton) {
    copyTelemetryJsonButton.addEventListener("click", async () => {
        if (!latestTelemetryPacket) {
            return;
        }
        try {
            await navigator.clipboard.writeText(JSON.stringify(latestTelemetryPacket, null, 2));
            telemetryCopyStatus.textContent = "Latest telemetry JSON copied.";
        } catch (error) {
            console.error("Could not copy telemetry JSON.", error);
            telemetryCopyStatus.textContent = "Clipboard access failed. Select and copy the JSON from the terminal.";
        }
    });
}

function createTelemetryPacket(siteId, esp32Node, energyKwh, irradiance, capacityKw) {
    const expectedEnergyKwh = capacityKw * irradiance;
    const calculatedPr = expectedEnergyKwh > 0
        ? Math.round((energyKwh / expectedEnergyKwh) * 1000) / 10
        : 0;
    return {
        timestamp: new Date().toISOString(),
        siteId: Number(siteId),
        esp32Node,
        energyKwh,
        irradiance,
        calculatedPr,
        status: calculatedPr < 75 ? "LOW PR" : "OPTIMAL"
    };
}

async function readTelemetryResponse(response) {
    const text = await response.text();
    if (!text) {
        return null;
    }
    try {
        return JSON.parse(text);
    } catch {
        return text;
    }
}

async function postTelemetryPacket(packet, readingDate) {
    const requestPayload = readingDate ? { ...packet, readingDate } : packet;
    let streamLogged = false;
    try {
        const response = await fetch("/api/telemetry", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(requestPayload)
        });
        const responseBody = await readTelemetryResponse(response);
        appendTelemetryStreamEntry(requestPayload, {
            status: response.status,
            statusText: response.statusText,
            body: responseBody
        });
        streamLogged = true;
        if (response.status !== 201) {
            throw new Error(`Telemetry request expected HTTP 201, received ${response.status}`);
        }
        return true;
    } catch (error) {
        const detail = error instanceof Error ? error.message : String(error);
        if (!streamLogged) {
            appendTelemetryStreamEntry(requestPayload, {
                status: "NETWORK ERROR",
                statusText: "No HTTP response",
                body: { error: detail }
            });
        }
        console.error("Could not send telemetry.", error);
        setSimulatorStatus(`Telemetry failed: ${detail}`);
        return false;
    }
}

async function refreshAfterTelemetry(siteId) {
    headerSiteSelector.value = String(siteId);
    selectedDashboardSiteId = String(siteId);
    try {
        await refreshDashboardData();
        window.history.replaceState(null, "", `/?siteId=${encodeURIComponent(siteId)}`);
        return true;
    } catch (error) {
        console.error("Telemetry was saved, but the dashboard could not refresh.", error);
        setSimulatorStatus("Telemetry saved, but dashboard refresh failed. Refresh the page to see it.");
        return false;
    }
}

async function sendSimulatorTelemetry(button) {
    const siteSelector = document.querySelector(".site-switcher select");
    const selectedSite = siteSelector && siteSelector.selectedOptions[0];
    const capacityKw = selectedSite ? Number(selectedSite.dataset.capacityKw) : NaN;
    const preset = telemetryPresets[button.dataset.simulatorPreset];

    if (!selectedSite || !Number.isFinite(capacityKw) || capacityKw <= 0 || !preset) {
        setSimulatorStatus("Select a valid site before sending telemetry.");
        return;
    }

    const irradiance = Number(randomBetween(preset.irradiance).toFixed(1));
    const performanceRatio = randomBetween(preset.performanceRatio);
    const energyKwh = Number((capacityKw * irradiance * performanceRatio).toFixed(1));
    const packet = createTelemetryPacket(
        selectedSite.value,
        `ESP32-${selectedSite.value}-SIM`,
        energyKwh,
        irradiance,
        capacityKw
    );
    simulatorButtons.forEach((simulatorButton) => {
        simulatorButton.disabled = true;
    });
    setSimulatorStatus("Sending telemetry...");

    try {
        const sent = await postTelemetryPacket(packet);
        if (!sent) {
            return;
        }
        setSimulatorStatus("Telemetry received; updating dashboard...");
        if (!await refreshAfterTelemetry(selectedSite.value)) {
            return;
        }
        setSimulatorStatus(`Reading sent for ${selectedSite.textContent.trim()}.`);
    } finally {
        simulatorButtons.forEach((simulatorButton) => {
            simulatorButton.disabled = false;
        });
    }
}

const readingForm = document.getElementById("readingForm");
if (readingForm) {
    readingForm.addEventListener("submit", async (event) => {
        event.preventDefault();
        const formData = new FormData(readingForm);
        const siteSelector = document.getElementById("readingSite");
        const selectedSite = siteSelector.selectedOptions[0];
        const siteId = Number(formData.get("siteId"));
        const capacityKw = selectedSite ? Number(selectedSite.dataset.capacityKw) : NaN;
        const energyKwh = Number(formData.get("energyKwh"));
        const irradiance = Number(formData.get("irradiance"));
        const readingDate = String(formData.get("readingDate"));

        if (!selectedSite || !Number.isFinite(siteId) || !Number.isFinite(capacityKw) || capacityKw <= 0
            || !Number.isFinite(energyKwh) || !Number.isFinite(irradiance)) {
            setSimulatorStatus("Enter a valid site, energy, irradiance, and date.");
            return;
        }

        const packet = createTelemetryPacket(
            siteId,
            `ESP32-${siteId}-MANUAL`,
            energyKwh,
            irradiance,
            capacityKw
        );
        const submitButton = readingForm.querySelector('button[type="submit"]');
        submitButton.disabled = true;
        setSimulatorStatus("Sending manual reading...");

        try {
            if (!await postTelemetryPacket(packet, readingDate)) {
                return;
            }
            setSimulatorStatus("Reading saved; updating dashboard...");
            if (!await refreshAfterTelemetry(siteId)) {
                return;
            }
            document.getElementById("energyKwh").value = "";
            document.getElementById("irradiance").value = "";
            setSimulatorStatus(`Manual reading saved for ${selectedSite.textContent.trim()}.`);
        } finally {
            submitButton.disabled = false;
        }
    });
}

simulatorButtons.forEach((button) => {
    button.addEventListener("click", () => {
        sendSimulatorTelemetry(button);
    });
});

let previouslyFocusedElement;

function closeModal(modal) {
    modal.hidden = true;
    modal.setAttribute("aria-hidden", "true");
    document.body.classList.remove("modal-open");
    if (previouslyFocusedElement) {
        previouslyFocusedElement.focus();
    }
}

document.querySelectorAll("[data-modal-open]").forEach((trigger) => {
    trigger.addEventListener("click", () => {
        const modal = document.getElementById(trigger.dataset.modalOpen);
        if (!modal) {
            return;
        }

        previouslyFocusedElement = trigger;
        modal.hidden = false;
        modal.setAttribute("aria-hidden", "false");
        document.body.classList.add("modal-open");
        const firstInput = modal.querySelector("input");
        if (firstInput) {
            firstInput.focus();
        }
    });
});

const fleetSiteGrid = document.getElementById("fleetSiteGrid");
const fleetOverviewStatus = document.getElementById("fleetOverviewStatus");

function appendFleetMetric(container, label, value) {
    const row = document.createElement("div");
    row.className = "fleet-site-metric";

    const name = document.createElement("span");
    name.textContent = label;
    const metric = document.createElement("strong");
    metric.textContent = value;

    row.append(name, metric);
    container.append(row);
}

function createFleetSiteCard(site) {
    const card = document.createElement("button");
    card.type = "button";
    card.className = "fleet-site-card";
    card.dataset.fleetSiteId = String(site.siteId);
    if (card.dataset.fleetSiteId === headerSiteSelector.value) {
        card.classList.add("selected");
    }

    const heading = document.createElement("div");
    heading.className = "fleet-site-card-heading";

    const name = document.createElement("span");
    name.className = "fleet-site-name";
    name.textContent = site.siteName;

    const status = document.createElement("span");
    status.className = `status-pill ${
        site.status === "OPTIMAL" ? "status-optimal"
            : site.status === "LOW PR" ? "status-low"
                : "status-no-data"
    }`;
    status.textContent = site.status;

    heading.append(name, status);
    card.append(heading);

    const metrics = document.createElement("div");
    metrics.className = "fleet-site-metrics";
    appendFleetMetric(metrics, "Capacity (kWp)", `${formatAnalysisNumber(site.capacityKw, 1)} kWp`);
    appendFleetMetric(
        metrics,
        "Latest Irradiance",
        site.latestIrradiance == null ? "—" : `${formatAnalysisNumber(site.latestIrradiance, 1)} kWh/m²`
    );
    appendFleetMetric(
        metrics,
        "Current PR (%)",
        site.currentPerformanceRatio == null ? "—" : `${formatAnalysisNumber(site.currentPerformanceRatio, 1)}%`
    );
    card.append(metrics);
    return card;
}

async function loadFleetOverview() {
    fleetOverviewStatus.textContent = "Loading site summaries...";
    fleetSiteGrid.replaceChildren();

    try {
        const response = await fetch("/api/fleet");
        if (!response.ok) {
            throw new Error(`Fleet overview request failed (${response.status})`);
        }

        const sites = await response.json();
        if (sites.length === 0) {
            fleetOverviewStatus.textContent = "No solar sites have been added yet.";
            return;
        }

        fleetSiteGrid.replaceChildren(...sites.map(createFleetSiteCard));
        fleetOverviewStatus.textContent = `Showing ${sites.length} site${sites.length === 1 ? "" : "s"}. Select a card to switch the dashboard.`;
    } catch (error) {
        console.error("Could not load the fleet overview.", error);
        const detail = error instanceof Error ? error.message : String(error);
        fleetOverviewStatus.textContent = `Fleet overview unavailable: ${detail}`;
    }
}

document.querySelector("[data-fleet-load]").addEventListener("click", loadFleetOverview);

fleetSiteGrid.addEventListener("click", async (event) => {
    const card = event.target instanceof Element
        ? event.target.closest("button[data-fleet-site-id]")
        : null;
    if (!(card instanceof HTMLButtonElement)) {
        return;
    }

    card.disabled = true;
    const switched = await switchSelectedSite(card.dataset.fleetSiteId);
    card.disabled = false;
    if (switched) {
        closeModal(document.getElementById("fleetOverviewModal"));
    }
});

const stringHeatmapGrid = document.getElementById("stringHeatmapGrid");
const stringDetailsPopover = document.getElementById("stringDetailsPopover");
const stringDispatches = new Set();
const stringPerformanceOffsets = [16, 12, 8, 2, 14, 10, 4, -3, 11, 6, 0, -12];
let activeStringTile = null;
let activeStringData = null;

function getStringPerformanceClass(performanceRatio) {
    if (performanceRatio >= 80) {
        return { className: "heatmap-healthy", label: "Healthy" };
    }
    if (performanceRatio >= 75) {
        return { className: "heatmap-watch", label: "Monitor" };
    }
    return { className: "heatmap-soiled", label: "Soiled" };
}

function renderRooftopHeatmap() {
    closeStringPopover(false);
    const selectedOption = headerSiteSelector && headerSiteSelector.selectedOptions[0];
    if (!selectedOption) {
        stringHeatmapGrid.replaceChildren();
        return;
    }

    const siteId = selectedOption.value;
    const siteName = selectedOption.dataset.siteName || selectedOption.textContent.trim();
    const hasReadings = document.querySelectorAll("#readingsTable tbody tr").length > 0;
    const latestPrElement = document.getElementById("latestPrValue");
    const currentPr = latestPrElement ? parseCopilotNumber(latestPrElement.textContent) : null;
    const hasCurrentPr = hasReadings && currentPr !== null;
    const baselinePr = hasCurrentPr ? currentPr : 82;
    const siteSeed = Array.from(siteId).reduce((sum, character) => sum + character.charCodeAt(0), 0);

    document.getElementById("heatmapSiteContext").textContent = hasCurrentPr
        ? `Simulated string readings for ${siteName}, based on latest site PR of ${formatAnalysisNumber(baselinePr, 1)}%.`
        : `Simulated string readings for ${siteName}, using an 82% baseline because no site readings are available yet.`;

    const panels = Array.from({ length: 12 }, (_, index) => {
        const row = String.fromCharCode(65 + Math.floor(index / 4));
        const panelNumber = (index % 4) + 1;
        const stringId = `${row}${panelNumber}`;
        const siteJitter = ((siteSeed + index * 7) % 5) - 2;
        const performanceRatio = Math.min(
            100,
            Math.max(0, baselinePr + stringPerformanceOffsets[index] + siteJitter)
        );
        const thermalVariation = ((siteSeed + index * 17) % 90) / 10;
        const cellTemperature = 30 + thermalVariation + Math.max(0, 80 - performanceRatio) * 0.08;
        const dustOpacity = Math.min(
            100,
            Math.max(0, Math.round((100 - performanceRatio) * 1.6 + ((siteSeed + index * 11) % 8)))
        );

        return {
            key: `${siteId}:${stringId}`,
            stringId,
            label: `String ${stringId}`,
            nodeId: `ESP32-${siteId}-${stringId}`,
            performanceRatio,
            cellTemperature,
            dustOpacity
        };
    });

    stringHeatmapGrid.replaceChildren(...panels.map(createStringTile));
}

function createStringTile(panel) {
    const status = getStringPerformanceClass(panel.performanceRatio);
    const alreadyDispatched = stringDispatches.has(panel.key);
    const tileState = alreadyDispatched ? "Wash Dispatched" : status.label;
    const tile = document.createElement("button");
    tile.type = "button";
    tile.className = `string-tile ${status.className}`;
    tile.dataset.stringKey = panel.key;
    tile.setAttribute("aria-haspopup", "dialog");
    tile.setAttribute("aria-expanded", "false");
    tile.setAttribute(
        "aria-label",
        `${panel.label}: ${formatAnalysisNumber(panel.performanceRatio, 1)}% PR, ${tileState}. View string details.`
    );

    const name = document.createElement("span");
    name.className = "string-tile-name";
    name.textContent = panel.label;

    const pr = document.createElement("span");
    pr.className = "string-tile-pr";
    pr.textContent = `${formatAnalysisNumber(panel.performanceRatio, 1)}%`;

    const state = document.createElement("span");
    state.className = "string-tile-state";
    state.textContent = tileState;
    if (alreadyDispatched) {
        tile.classList.add("wash-dispatched");
    }

    tile.append(name, pr, state);
    tile.addEventListener("click", () => openStringPopover(panel, tile));
    return tile;
}

function openStringPopover(panel, tile) {
    if (activeStringTile === tile && !stringDetailsPopover.hidden) {
        closeStringPopover(true);
        return;
    }

    closeStringPopover(false);
    activeStringTile = tile;
    activeStringData = panel;
    tile.classList.add("is-selected");
    tile.setAttribute("aria-expanded", "true");

    document.getElementById("stringPopoverTitle").textContent = panel.label;
    document.getElementById("stringPopoverPr").textContent =
        `${formatAnalysisNumber(panel.performanceRatio, 1)}% PR · ${getStringPerformanceClass(panel.performanceRatio).label}`;
    document.getElementById("stringNodeId").textContent = panel.nodeId;
    document.getElementById("stringCellTemperature").textContent =
        `${formatAnalysisNumber(panel.cellTemperature, 1)} °C`;
    document.getElementById("stringDustOpacity").textContent = `${panel.dustOpacity}%`;

    const alreadyDispatched = stringDispatches.has(panel.key);
    const dispatchButton = document.getElementById("dispatchWashButton");
    dispatchButton.disabled = alreadyDispatched;
    dispatchButton.textContent = alreadyDispatched ? "Wash Dispatched" : "Dispatch Wash";
    document.getElementById("washDispatchStatus").textContent = alreadyDispatched
        ? "A simulated wash request has already been dispatched for this string."
        : "Dispatch is simulated in this dashboard; no physical wash controller is connected.";

    stringDetailsPopover.hidden = false;
    positionStringPopover(tile);
    document.getElementById("closeStringPopover").focus();
}

function positionStringPopover(tile) {
    const tileRect = tile.getBoundingClientRect();
    const popoverRect = stringDetailsPopover.getBoundingClientRect();
    const margin = 12;
    let left = tileRect.right + 10;
    if (left + popoverRect.width > window.innerWidth - margin) {
        left = tileRect.left - popoverRect.width - 10;
    }
    left = Math.max(margin, Math.min(left, window.innerWidth - popoverRect.width - margin));

    let top = tileRect.top + (tileRect.height - popoverRect.height) / 2;
    top = Math.max(margin, Math.min(top, window.innerHeight - popoverRect.height - margin));
    stringDetailsPopover.style.left = `${left}px`;
    stringDetailsPopover.style.top = `${top}px`;
}

function closeStringPopover(returnFocus) {
    const tileToFocus = activeStringTile;
    if (activeStringTile) {
        activeStringTile.classList.remove("is-selected");
        activeStringTile.setAttribute("aria-expanded", "false");
    }
    stringDetailsPopover.hidden = true;
    activeStringTile = null;
    activeStringData = null;
    if (returnFocus && tileToFocus) {
        tileToFocus.focus();
    }
}

document.getElementById("closeStringPopover").addEventListener("click", () => closeStringPopover(true));
document.getElementById("dispatchWashButton").addEventListener("click", () => {
    if (!activeStringData || stringDispatches.has(activeStringData.key)) {
        return;
    }

    stringDispatches.add(activeStringData.key);
    const tileState = activeStringTile.querySelector(".string-tile-state");
    tileState.textContent = "Wash Dispatched";
    activeStringTile.classList.add("wash-dispatched");
    activeStringTile.setAttribute(
        "aria-label",
        `${activeStringData.label}: ${formatAnalysisNumber(activeStringData.performanceRatio, 1)}% PR, Wash Dispatched. View string details.`
    );

    const dispatchButton = document.getElementById("dispatchWashButton");
    dispatchButton.disabled = true;
    dispatchButton.textContent = "Wash Dispatched";
    document.getElementById("washDispatchStatus").textContent =
        `Simulated wash request dispatched to ${activeStringData.nodeId}. No physical controller was activated.`;
});

document.addEventListener("click", (event) => {
    const target = event.target instanceof Element ? event.target : null;
    if (!activeStringTile || !target || stringDetailsPopover.contains(target)
        || target.closest(".string-tile")) {
        return;
    }
    closeStringPopover(false);
});

window.addEventListener("resize", () => closeStringPopover(false));
window.addEventListener("scroll", () => closeStringPopover(false), true);

const copilotDrawer = document.getElementById("solarGridCopilot");
const copilotToggle = document.getElementById("copilotToggle");
const copilotClose = document.getElementById("copilotClose");
const copilotContextSummary = document.getElementById("copilotContextSummary");
const copilotMessages = document.getElementById("copilotMessages");
const copilotForm = document.getElementById("copilotForm");
const copilotInput = document.getElementById("copilotInput");
const copilotSend = document.getElementById("copilotSend");
const copilotStatus = document.getElementById("copilotStatus");
const copilotPromptButtons = Array.from(document.querySelectorAll("[data-copilot-prompt]"));
let copilotRequestInProgress = false;

function parseCopilotNumber(text) {
    const numericText = text.replace(/[^0-9.-]/g, "");
    if (!numericText) {
        return null;
    }
    const value = Number(numericText);
    return Number.isFinite(value) ? value : null;
}

function getCopilotContext() {
    const selectedOption = headerSiteSelector && headerSiteSelector.selectedOptions[0];
    const latestPrElement = document.getElementById("latestPrValue");
    const readingRows = Array.from(document.querySelectorAll("#readingsTable tbody tr"));
    const recentReadings = readingRows.slice(0, 5).map((row) => {
        const cells = Array.from(row.cells);
        return {
            timestamp: cells[0] ? cells[0].textContent.trim() : "Time unavailable",
            energyKwh: cells[2] ? parseCopilotNumber(cells[2].textContent) : null,
            irradiance: cells[3] ? parseCopilotNumber(cells[3].textContent) : null,
            performanceRatio: cells[4] ? parseCopilotNumber(cells[4].textContent) : null
        };
    });

    return {
        siteId: selectedOption ? selectedOption.value : "",
        siteName: selectedOption
            ? selectedOption.dataset.siteName || selectedOption.textContent.trim()
            : "No site selected",
        capacityKw: selectedOption ? parseCopilotNumber(selectedOption.dataset.capacityKw || "") : null,
        latestPr: latestPrElement ? parseCopilotNumber(latestPrElement.textContent) : null,
        activeWarningCount: document.querySelectorAll("#alerts-section [data-alert-resolve]").length,
        recentReadings
    };
}

function updateCopilotContextSummary() {
    const context = getCopilotContext();
    const capacity = context.capacityKw === null
        ? "capacity unavailable"
        : `${formatAnalysisNumber(context.capacityKw, 1)} kWp`;
    const latestPr = context.latestPr === null
        ? "PR unavailable"
        : `${formatAnalysisNumber(context.latestPr, 1)}% PR`;
    copilotContextSummary.textContent =
        `${context.siteName} · ${capacity} · ${latestPr} · ${context.activeWarningCount} active warning`
        + `${context.activeWarningCount === 1 ? "" : "s"}`;
}

function appendCopilotMessage(role, text) {
    const message = document.createElement("article");
    message.className = `copilot-message copilot-message-${role}`;

    const author = document.createElement("span");
    author.className = "copilot-message-author";
    author.textContent = role === "user" ? "You" : "Copilot";

    const content = document.createElement("p");
    content.textContent = text;
    message.append(author, content);
    copilotMessages.append(message);
    copilotMessages.scrollTop = copilotMessages.scrollHeight;
}

function setCopilotOpen(isOpen) {
    copilotDrawer.hidden = !isOpen;
    copilotToggle.setAttribute("aria-expanded", String(isOpen));
    copilotToggle.setAttribute(
        "aria-label",
        isOpen ? "Close SolarGrid AI Copilot" : "Open SolarGrid AI Copilot"
    );
    if (isOpen) {
        updateCopilotContextSummary();
        copilotInput.focus();
    } else {
        copilotToggle.focus();
    }
}

function summarizeWeatherNormalizedEnergy(snapshot) {
    if (!Array.isArray(snapshot.dailyEnergy)) {
        throw new Error("Site analysis response is missing daily weather-normalized energy.");
    }
    const totals = snapshot.dailyEnergy.reduce((sum, day) => {
        const actual = Number(day.actualEnergyKwh);
        const expected = Number(day.expectedEnergyKwh);
        if (!Number.isFinite(actual) || !Number.isFinite(expected) || actual < 0 || expected < 0) {
            throw new Error("Site analysis response contains invalid daily energy values.");
        }
        return { actual: sum.actual + actual, expected: sum.expected + expected };
    }, { actual: 0, expected: 0 });

    return {
        actualKwh: totals.actual,
        expectedKwh: totals.expected,
        performanceRatio: totals.expected > 0 ? totals.actual / totals.expected * 100 : null
    };
}

function getWeatherRecommendation(weather) {
    if (weather.performanceRatio === null) {
        return "There is not enough irradiance-normalized energy data for a weather-adjusted comparison yet.";
    }

    const normalizedPr = formatAnalysisNumber(weather.performanceRatio, 1);
    if (weather.performanceRatio < 75) {
        return `Actual generation is ${normalizedPr}% of weather-normalized expected energy. Since expected energy is scaled to measured irradiance, the shortfall is not explained by cloud cover alone. Inspect panel soiling and shading, verify the irradiance sensor and inverter alarms, then compare PR after safe cleaning.`;
    }
    if (weather.performanceRatio < 90) {
        return `Actual generation is ${normalizedPr}% of weather-normalized expected energy. Review recent low-PR readings, check for localized shading or sensor drift, and trend the next readings before scheduling a full cleaning.`;
    }
    return `Actual generation is ${normalizedPr}% of weather-normalized expected energy over the seven-day window. No broad weather-adjusted shortfall is evident; monitor any isolated low-PR readings and confirm sensor consistency.`;
}

function formatRecentReadings(readings) {
    if (readings.length === 0) {
        return "No recent readings are available on this dashboard.";
    }
    return readings.map((reading) => {
        const pr = reading.performanceRatio === null
            ? "PR unavailable"
            : `${formatAnalysisNumber(reading.performanceRatio, 1)}% PR`;
        const energy = reading.energyKwh === null
            ? "energy unavailable"
            : `${formatAnalysisNumber(reading.energyKwh, 1)} kWh`;
        const irradiance = reading.irradiance === null
            ? "irradiance unavailable"
            : `${formatAnalysisNumber(reading.irradiance, 1)} kWh/m²`;
        return `• ${reading.timestamp}: ${pr}, ${energy}, ${irradiance}`;
    }).join("\n");
}

function findCleaningCost(prompt) {
    const currencyCost = prompt.match(/(?:₹|inr|rs\.?)\s*([\d,]+(?:\.\d+)?)/i);
    const labeledCost = prompt.match(/cost\s*(?:is|:|=)?\s*([\d,]+(?:\.\d+)?)/i);
    const match = currencyCost || labeledCost;
    if (!match) {
        return null;
    }
    const cost = Number(match[1].replace(/,/g, ""));
    return Number.isFinite(cost) && cost > 0 ? cost : null;
}

function createCopilotResponse(prompt, context, snapshot) {
    const energyLostKwh = Number(snapshot.estimatedEnergyLostKwh);
    const estimatedSavingsInr = Number(snapshot.estimatedFinancialLossInr);
    if (!Number.isFinite(energyLostKwh) || energyLostKwh < 0
        || !Number.isFinite(estimatedSavingsInr) || estimatedSavingsInr < 0) {
        throw new Error("Site analysis response is missing valid energy-loss estimates.");
    }
    const weather = summarizeWeatherNormalizedEnergy(snapshot);
    const recoverySummary = `Seven-day PR-target shortfall: ${formatAnalysisNumber(energyLostKwh, 2)} kWh.`
        + ` At ₹7.50/kWh, the estimated recovery value is ₹${formatAnalysisNumber(estimatedSavingsInr, 2)}.`;
    const weatherSummary = `Weather-normalized actual/expected energy: `
        + `${formatAnalysisNumber(weather.actualKwh, 1)} / ${formatAnalysisNumber(weather.expectedKwh, 1)} kWh.`;
    const recommendation = getWeatherRecommendation(weather);
    const normalizedPrompt = prompt.toLowerCase();
    const latestReading = context.recentReadings[0];
    const previousReading = context.recentReadings[1];
    const prChange = latestReading && previousReading
        && latestReading.performanceRatio !== null
        && previousReading.performanceRatio !== null
        ? `\nPR change vs. previous reading: ${
            latestReading.performanceRatio - previousReading.performanceRatio >= 0 ? "+" : ""
        }${formatAnalysisNumber(
            latestReading.performanceRatio - previousReading.performanceRatio,
            1
        )} percentage points`
        : "";
    const siteAndPr = `${context.siteName} (${context.capacityKw === null
        ? "capacity unavailable"
        : `${formatAnalysisNumber(context.capacityKw, 1)} kWp`})`
        + `\nLatest PR: ${context.recentReadings.length === 0 || context.latestPr === null
            ? "No reading available"
            : `${formatAnalysisNumber(context.latestPr, 1)}%`}`
        + prChange
        + `\nActive soiling warnings: ${context.activeWarningCount}`;

    if (normalizedPrompt.includes("work order") || normalizedPrompt.includes("maintenance")) {
        const priority = context.activeWarningCount > 0
            || (context.recentReadings.length > 0
                && context.latestPr !== null
                && context.latestPr < 75)
            ? "High"
            : "Routine";
        return `Maintenance work order draft — ${context.siteName}\n`
            + `Priority: ${priority}\n`
            + `${siteAndPr}\n`
            + `${recoverySummary}\n`
            + `Weather check: ${weatherSummary}\n`
            + `Recommended tasks:\n`
            + `1. Verify inverter alarms and irradiance-sensor readings.\n`
            + `2. Inspect modules for dust, soiling, or new shade; clean only under site safety procedures.\n`
            + `3. Record post-maintenance telemetry and confirm PR recovery against irradiance-normalized energy.\n`
            + `Recent readings:\n${formatRecentReadings(context.recentReadings)}\n`
            + `This is a draft for operator review; the recovery value is an estimate, not a guarantee.`;
    }

    if (normalizedPrompt.includes("roi") || normalizedPrompt.includes("clean")) {
        const cleaningCost = findCleaningCost(prompt);
        let roiSummary = "A true cleaning ROI needs the cleaning cost. Add a cost (for example, “cleaning cost ₹500”) to estimate net return.";
        if (cleaningCost !== null) {
            const roiPercent = (estimatedSavingsInr - cleaningCost) / cleaningCost * 100;
            roiSummary = `At a stated cleaning cost of ₹${formatAnalysisNumber(cleaningCost, 2)}, `
                + `the estimated seven-day gross recovery value is ₹${formatAnalysisNumber(estimatedSavingsInr, 2)} `
                + `(${formatAnalysisNumber(roiPercent, 1)}% net ROI by value).`;
        }
        return `${siteAndPr}\n${recoverySummary}\n${roiSummary}\n`
            + `${weatherSummary}\n${recommendation}\n`
            + `Recent readings:\n${formatRecentReadings(context.recentReadings)}\n`
            + `The estimate uses readings below the 75% PR target in the last seven days and ₹7.50 per recovered kWh; recovery is not guaranteed.`;
    }

    return `${siteAndPr}\n${recoverySummary}\n${weatherSummary}\n`
        + `Active warnings are counted from unresolved LOW PR alerts. Recent readings:\n`
        + `${formatRecentReadings(context.recentReadings)}\n\n`
        + `Recommendation: ${recommendation}`;
}

async function submitCopilotPrompt(prompt) {
    const cleanPrompt = prompt.trim();
    if (!cleanPrompt || copilotRequestInProgress) {
        return;
    }

    const context = getCopilotContext();
    appendCopilotMessage("user", cleanPrompt);
    copilotStatus.textContent = "Checking live site analysis…";
    copilotRequestInProgress = true;
    copilotSend.disabled = true;
    copilotInput.disabled = true;
    copilotPromptButtons.forEach((button) => {
        button.disabled = true;
    });

    try {
        if (!context.siteId) {
            throw new Error("No solar site is selected.");
        }
        const response = await fetch(`/api/analysis?siteId=${encodeURIComponent(context.siteId)}`);
        if (!response.ok) {
            throw new Error(`Site analysis request failed (${response.status})`);
        }
        const snapshot = await response.json();
        appendCopilotMessage("assistant", createCopilotResponse(cleanPrompt, context, snapshot));
        copilotStatus.textContent = "Analysis is based on the selected site's dashboard data and last seven days.";
    } catch (error) {
        console.error("Could not generate the SolarGrid Copilot response.", error);
        const detail = error instanceof Error ? error.message : String(error);
        appendCopilotMessage("assistant", `I couldn't retrieve the live site analysis: ${detail} Please try again.`);
        copilotStatus.textContent = "Live analysis unavailable.";
    } finally {
        copilotRequestInProgress = false;
        copilotSend.disabled = false;
        copilotInput.disabled = false;
        copilotPromptButtons.forEach((button) => {
            button.disabled = false;
        });
    }
}

copilotToggle.addEventListener("click", () => {
    setCopilotOpen(copilotDrawer.hidden);
});
copilotClose.addEventListener("click", () => setCopilotOpen(false));
copilotForm.addEventListener("submit", (event) => {
    event.preventDefault();
    const prompt = copilotInput.value;
    copilotInput.value = "";
    submitCopilotPrompt(prompt);
});
copilotPromptButtons.forEach((button) => {
    button.addEventListener("click", () => submitCopilotPrompt(button.dataset.copilotPrompt));
});
renderRooftopHeatmap();
updateCopilotContextSummary();

document.querySelectorAll("[data-modal-close]").forEach((button) => {
    button.addEventListener("click", () => {
        const modal = button.closest('[role="dialog"]');
        if (modal) {
            closeModal(modal);
        }
    });
});

document.querySelectorAll(".modal-backdrop").forEach((modal) => {
    modal.addEventListener("click", (event) => {
        if (event.target === modal) {
            closeModal(modal);
        }
    });
});

document.addEventListener("keydown", (event) => {
    if (event.key === "Escape") {
        const openModal = document.querySelector('.modal-backdrop[aria-hidden="false"]');
        if (openModal) {
            closeModal(openModal);
        } else if (!stringDetailsPopover.hidden) {
            closeStringPopover(true);
        } else if (!copilotDrawer.hidden) {
            setCopilotOpen(false);
        }
    }
});
