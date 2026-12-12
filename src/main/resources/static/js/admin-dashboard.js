document.addEventListener("DOMContentLoaded", function () {
    const energyCanvas = document.getElementById("stateEnergyChart");
    const prCanvas = document.getElementById("statePrChart");

    if (!energyCanvas || !prCanvas || typeof Chart === "undefined") {
        return;
    }

    const stateLabels = energyCanvas.dataset.states
        ? energyCanvas.dataset.states.split("|")
        : [];
    const actualValues = parseValues(energyCanvas.dataset.actual);
    const idealValues = parseValues(energyCanvas.dataset.ideal);
    const performanceValues = parseValues(prCanvas.dataset.prs);
    const canvasHeight = Math.max(260, stateLabels.length * 46);
    energyCanvas.parentElement.style.height = canvasHeight + "px";
    prCanvas.parentElement.style.height = canvasHeight + "px";

    new Chart(energyCanvas, {
        type: "bar",
        data: {
            labels: stateLabels,
            datasets: [
                {
                    label: "Actual Energy (kWh)",
                    data: actualValues,
                    backgroundColor: "rgba(37, 99, 235, 0.78)",
                    borderRadius: 4
                },
                {
                    label: "Ideal Clean Baseline (kWh)",
                    data: idealValues,
                    backgroundColor: "rgba(16, 185, 129, 0.68)",
                    borderRadius: 4
                }
            ]
        },
        options: chartOptions("kWh")
    });

    new Chart(prCanvas, {
        type: "bar",
        data: {
            labels: stateLabels,
            datasets: [
                {
                    label: "Weighted Average PR (%)",
                    data: performanceValues,
                    backgroundColor: "rgba(37, 99, 235, 0.78)",
                    borderRadius: 4
                },
                {
                    type: "line",
                    label: "75% Target",
                    data: stateLabels.map(function () { return 75; }),
                    borderColor: "#f59e0b",
                    borderDash: [6, 4],
                    borderWidth: 2,
                    pointRadius: 0,
                    fill: false
                }
            ]
        },
        options: chartOptions("%", 100)
    });

    function parseValues(value) {
        return value
            ? value.split("|").map(function (item) {
                const parsed = Number(item);
                return Number.isFinite(parsed) ? parsed : 0;
            })
            : [];
    }

    function chartOptions(unit, maxValue) {
        return {
            responsive: true,
            maintainAspectRatio: false,
            indexAxis: "y",
            interaction: {
                mode: "index",
                intersect: false
            },
            plugins: {
                legend: {
                    position: "bottom",
                    labels: {
                        usePointStyle: true,
                        boxWidth: 8,
                        font: { size: 11 }
                    }
                },
                tooltip: {
                    callbacks: {
                        label: function (context) {
                            return context.dataset.label + ": "
                                + Number(context.parsed.x).toLocaleString(undefined, {
                                    maximumFractionDigits: 1
                                }) + " " + unit;
                        }
                    }
                }
            },
            scales: {
                x: {
                    beginAtZero: true,
                    max: maxValue,
                    title: {
                        display: true,
                        text: unit
                    },
                    ticks: {
                        callback: function (value) {
                            return unit === "%" ? value + "%" : value;
                        }
                    }
                },
                y: {
                    type: "category",
                    ticks: {
                        autoSkip: false
                    },
                    title: {
                        display: false
                    }
                }
            }
        };
    }

});
