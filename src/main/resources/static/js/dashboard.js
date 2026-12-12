const chartCanvas = document.getElementById("prChart");

const siteSelector = document.getElementById("siteSelector");
if (siteSelector) {
    siteSelector.addEventListener("change", () => {
        siteSelector.form.submit();
    });
}

if (chartCanvas && window.Chart) {
    const dates = (chartCanvas.dataset.dates || "").split("|").filter(Boolean);
    const performanceRatios = (chartCanvas.dataset.prs || "")
        .split("|")
        .filter(Boolean)
        .map(Number);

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

    new Chart(chartCanvas, {
        type: "line",
        data: {
            labels: dates,
            datasets: [
                {
                    label: "Latest-day PR",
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
                    data: dates.map(() => 75),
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
                            return `Latest-day PR: ${Number(item.raw).toFixed(1)}%`;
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

const searchInput = document.getElementById("searchInput");
const readingRows = Array.from(document.querySelectorAll("#readingsTable tbody tr"));
const emptySearch = document.getElementById("emptySearch");

if (searchInput) {
    searchInput.addEventListener("input", () => {
        const searchTerm = searchInput.value.trim().toLocaleLowerCase();
        let visibleRows = 0;

        readingRows.forEach((row) => {
            const matches = row.textContent.toLocaleLowerCase().includes(searchTerm);
            row.hidden = !matches;
            if (matches) {
                visibleRows += 1;
            }
        });

        if (emptySearch) {
            emptySearch.hidden = visibleRows !== 0 || readingRows.length === 0;
        }
    });
}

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
        }
    }
});
