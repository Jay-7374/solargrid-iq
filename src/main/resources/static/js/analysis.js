function readSeries(canvas, key) {
    return (canvas.dataset[key] || "")
        .split("|")
        .filter(Boolean)
        .map(Number);
}

function readLabels(canvas) {
    return (canvas.dataset.labels || "").split("|").filter(Boolean);
}

const energyCanvas = document.getElementById("energyChart");
if (energyCanvas && window.Chart) {
    const labels = readLabels(energyCanvas);
    new Chart(energyCanvas, {
        type: "bar",
        data: {
            labels,
            datasets: [
                {
                    label: "Actual generation",
                    data: readSeries(energyCanvas, "actual"),
                    backgroundColor: "#2563eb",
                    borderRadius: 4
                },
                {
                    label: "Expected clean output",
                    data: readSeries(energyCanvas, "expected"),
                    backgroundColor: "#cbd5e1",
                    borderRadius: 4
                }
            ]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: { intersect: false, mode: "index" },
            plugins: {
                legend: { position: "bottom", labels: { usePointStyle: true, boxWidth: 8 } },
                tooltip: {
                    callbacks: {
                        label(item) {
                            return `${item.dataset.label}: ${Number(item.raw).toFixed(1)} kWh`;
                        }
                    }
                }
            },
            scales: {
                x: { grid: { display: false }, ticks: { maxRotation: 0, autoSkip: true } },
                y: { beginAtZero: true, title: { display: true, text: "Energy (kWh)" } }
            }
        }
    });
}

const prCanvas = document.getElementById("analysisPrChart");
if (prCanvas && window.Chart) {
    const labels = readLabels(prCanvas);
    new Chart(prCanvas, {
        type: "line",
        data: {
            labels,
            datasets: [
                {
                    label: "Average PR",
                    data: readSeries(prCanvas, "prs"),
                    borderColor: "#2563eb",
                    backgroundColor: "rgba(37, 99, 235, 0.12)",
                    borderWidth: 2.5,
                    fill: true,
                    tension: 0.3,
                    pointRadius: 3
                },
                {
                    label: "75% target",
                    data: labels.map(() => 75),
                    borderColor: "#cf6464",
                    borderWidth: 1.5,
                    borderDash: [6, 5],
                    pointRadius: 0,
                    fill: false
                }
            ]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: { intersect: false, mode: "index" },
            plugins: {
                legend: { position: "bottom", labels: { usePointStyle: true, boxWidth: 8 } },
                tooltip: {
                    callbacks: {
                        label(item) {
                            return `${item.dataset.label}: ${Number(item.raw).toFixed(1)}%`;
                        }
                    }
                }
            },
            scales: {
                x: { grid: { display: false }, ticks: { maxRotation: 0, autoSkip: true } },
                y: {
                    suggestedMin: 40,
                    suggestedMax: 100,
                    ticks: { callback(value) { return `${value}%`; } }
                }
            }
        }
    });
}
