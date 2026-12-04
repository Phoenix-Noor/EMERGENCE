package com.emergence.ui;

import com.emergence.agent.Agent;
import com.emergence.core.SimulationContext;
import com.emergence.game.StrategyType;
import com.emergence.social.Relationship;
import com.emergence.social.SocialNetwork;
import com.emergence.swarm.AgentGroup;
import com.emergence.swarm.GroupManager;
import com.emergence.world.Cell;
import com.emergence.world.Position;
import com.emergence.world.Terrain;
import com.emergence.world.World;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * High-performance JavaFX Canvas renderer for the 2D simulation world, resources,
 * groups, social links, and strategy-coded agents.
 */
public final class WorldRenderer {

    private static final Color BG_COLOR = Color.web("#0d1117");
    private static final Color BORDER_COLOR = Color.web("#30363d");
    private static final Color GRASS_COLOR = Color.web("#1b2e22");
    private static final Color FOREST_COLOR = Color.web("#13261b");
    private static final Color WATER_COLOR = Color.web("#142b47");
    private static final Color HAZARD_COLOR = Color.web("#4a1b1f");
    private static final Color SELECTED_RING = Color.web("#ffd166");
    private static final Color HOVER_RING = Color.web("#58a6ff");
    private static final Color SIGNAL_RING = Color.web("#d2a8ff");

    public record RelationshipHit(
            Agent source,
            Agent target,
            Relationship forward,
            Relationship reverse
    ) {
    }

    private double zoom = 1.0;
    private double offsetX = 0.0;
    private double offsetY = 0.0;

    private boolean showTerrain = true;
    private boolean showResources = true;
    private boolean showGroups = true;
    private boolean showSocial = true;
    private boolean showAgents = true;
    private boolean colorByStrategy = true;

    public static Color colorForStrategy(StrategyType type) {
        if (type == null) {
            return Color.web("#58a6ff");
        }
        return switch (type) {
            case ALWAYS_COOPERATE -> Color.web("#3fb950");
            case ALWAYS_DEFECT -> Color.web("#f85149");
            case TIT_FOR_TAT -> Color.web("#58a6ff");
            case RANDOM -> Color.web("#d2a8ff");
            case CONDITIONAL_COOPERATION -> Color.web("#2dd4bf");
            case RESOURCE_MAXIMIZER -> Color.web("#f0883e");
        };
    }

    public void adjustZoom(double factor, double pivotX, double pivotY) {
        double oldZoom = zoom;
        zoom = Math.max(0.4, Math.min(8.0, zoom * factor));
        double scaleChange = zoom / oldZoom;
        offsetX = pivotX - (pivotX - offsetX) * scaleChange;
        offsetY = pivotY - (pivotY - offsetY) * scaleChange;
    }

    public void pan(double dx, double dy) {
        offsetX += dx;
        offsetY += dy;
    }

    public void resetView() {
        zoom = 1.0;
        offsetX = 0.0;
        offsetY = 0.0;
    }

    public double getZoom() { return zoom; }

    public void setShowTerrain(boolean showTerrain) { this.showTerrain = showTerrain; }
    public void setShowResources(boolean showResources) { this.showResources = showResources; }
    public void setShowGroups(boolean showGroups) { this.showGroups = showGroups; }
    public void setShowSocial(boolean showSocial) { this.showSocial = showSocial; }
    public void setShowAgents(boolean showAgents) { this.showAgents = showAgents; }
    public void setColorByStrategy(boolean colorByStrategy) { this.colorByStrategy = colorByStrategy; }
    public boolean isColorByStrategy() { return colorByStrategy; }

    public Position screenToGrid(double screenX, double screenY, Canvas canvas, World world) {
        double cellSize = computeBaseCellSize(canvas, world) * zoom;
        if (cellSize <= 0) {
            return null;
        }
        int gx = (int) Math.floor((screenX - offsetX) / cellSize);
        int gy = (int) Math.floor((screenY - offsetY) / cellSize);
        if (world.isInBounds(gx, gy)) {
            return new Position(gx, gy);
        }
        return null;
    }

    public Agent findAgentAtScreen(double screenX, double screenY, Canvas canvas, SimulationContext context) {
        if (context == null || !showAgents || canvas == null) {
            return null;
        }
        World world = context.getWorld();
        double cellSize = computeBaseCellSize(canvas, world) * zoom;
        if (cellSize <= 0) {
            return null;
        }
        double hitRadius = Math.max(7.0, cellSize * 0.55);
        Agent best = null;
        double bestDist = Double.MAX_VALUE;
        for (Agent agent : context.getAgents()) {
            if (!agent.isAlive()) {
                continue;
            }
            double ax = offsetX + (agent.getPosition().x() + 0.5) * cellSize;
            double ay = offsetY + (agent.getPosition().y() + 0.5) * cellSize;
            double dist = Math.hypot(screenX - ax, screenY - ay);
            if (dist <= hitRadius && (dist < bestDist - 1e-6 || (Math.abs(dist - bestDist) <= 1e-6 && best != null && agent.getId() < best.getId()))) {
                bestDist = dist;
                best = agent;
            }
        }
        return best;
    }

    public RelationshipHit findRelationshipAtScreen(
            double screenX,
            double screenY,
            Canvas canvas,
            SimulationContext context,
            SocialNetwork socialNetwork
    ) {
        if (context == null || socialNetwork == null || !showSocial || canvas == null) {
            return null;
        }
        World world = context.getWorld();
        double cellSize = computeBaseCellSize(canvas, world) * zoom;
        if (cellSize <= 0) {
            return null;
        }
        Map<Long, Agent> aliveById = new HashMap<>();
        for (Agent a : context.getAgents()) {
            if (a.isAlive()) {
                aliveById.put(a.getId(), a);
            }
        }

        double hitThreshold = Math.max(6.0, cellSize * 0.35);
        double bestDist = Double.MAX_VALUE;
        RelationshipHit bestHit = null;

        for (Agent src : aliveById.values()) {
            double sx = offsetX + (src.getPosition().x() + 0.5) * cellSize;
            double sy = offsetY + (src.getPosition().y() + 0.5) * cellSize;
            for (Relationship rel : socialNetwork.getOutgoingRelationships(src.getId())) {
                Agent dst = aliveById.get(rel.getTargetId());
                if (dst == null) {
                    continue;
                }
                double dx = offsetX + (dst.getPosition().x() + 0.5) * cellSize;
                double dy = offsetY + (dst.getPosition().y() + 0.5) * cellSize;
                if (Math.hypot(dx - sx, dy - sy) < 1e-3) {
                    continue;
                }
                double dist = pointToSegmentDistance(screenX, screenY, sx, sy, dx, dy);
                if (dist <= hitThreshold && dist < bestDist) {
                    bestDist = dist;
                    Relationship reverse = socialNetwork.getRelationship(dst.getId(), src.getId());
                    bestHit = new RelationshipHit(src, dst, rel, reverse);
                }
            }
        }
        return bestHit;
    }

    private static double pointToSegmentDistance(double px, double py, double x1, double y1, double x2, double y2) {
        double vx = x2 - x1;
        double vy = y2 - y1;
        double wx = px - x1;
        double wy = py - y1;
        double lenSq = vx * vx + vy * vy;
        if (lenSq < 1e-9) {
            return Math.hypot(px - x1, py - y1);
        }
        double t = Math.max(0.0, Math.min(1.0, (wx * vx + wy * vy) / lenSq));
        double projX = x1 + t * vx;
        double projY = y1 + t * vy;
        return Math.hypot(px - projX, py - projY);
    }

    public void render(Canvas canvas, SimulationContext context, GroupManager groupManager, SocialNetwork socialNetwork, Long selectedAgentId) {
        render(canvas, context, groupManager, socialNetwork, selectedAgentId, null, null);
    }

    public void render(
            Canvas canvas,
            SimulationContext context,
            GroupManager groupManager,
            SocialNetwork socialNetwork,
            Long selectedAgentId,
            Long hoveredAgentId,
            RelationshipHit hoveredRelationship
    ) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();

        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, w, h);

        if (context == null) {
            return;
        }

        World world = context.getWorld();
        double cellSize = computeBaseCellSize(canvas, world) * zoom;

        gc.save();
        gc.translate(offsetX, offsetY);

        for (int x = 0; x < world.getWidth(); x++) {
            for (int y = 0; y < world.getHeight(); y++) {
                Cell cell = world.getCell(x, y);
                double px = x * cellSize;
                double py = y * cellSize;

                if (showTerrain) {
                    gc.setFill(terrainColor(cell.getTerrain()));
                    gc.fillRect(px, py, cellSize + 0.4, cellSize + 0.4);
                }

                if (showResources && cell.getResourceAmount() > 0.01) {
                    double ratio = Math.min(1.0, cell.getResourceAmount() / cell.getMaxResource());
                    gc.setFill(Color.color(0.25, 0.85, 0.42, 0.25 + 0.65 * ratio));
                    double pad = cellSize * 0.20;
                    double size = Math.max(1.5, cellSize - 2 * pad);
                    gc.fillRect(px + pad, py + pad, size, size);
                }
            }
        }

        gc.setStroke(BORDER_COLOR);
        gc.setLineWidth(1.0);
        gc.strokeRect(0, 0, world.getWidth() * cellSize, world.getHeight() * cellSize);

        Map<Long, Agent> aliveById = new HashMap<>();
        for (Agent a : context.getAgents()) {
            if (a.isAlive()) {
                aliveById.put(a.getId(), a);
            }
        }

        if (showGroups && groupManager != null) {
            for (AgentGroup group : groupManager.getGroups()) {
                Color groupColor = Color.hsb((group.getId() * 67.0) % 360.0, 0.75, 0.92, 0.45);
                double cx = (group.getCentroid().x() + 0.5) * cellSize;
                double cy = (group.getCentroid().y() + 0.5) * cellSize;
                gc.setStroke(groupColor);
                gc.setLineWidth(Math.max(0.8, cellSize * 0.12));
                for (Long memberId : group.getMemberIds()) {
                    Agent agent = aliveById.get(memberId);
                    if (agent != null) {
                        double ax = (agent.getPosition().x() + 0.5) * cellSize;
                        double ay = (agent.getPosition().y() + 0.5) * cellSize;
                        gc.strokeLine(ax, ay, cx, cy);
                    }
                }
                gc.setFill(groupColor);
                double r = Math.max(2.0, cellSize * 0.34);
                gc.fillOval(cx - r, cy - r, r * 2, r * 2);
            }
        }

        if (showSocial && socialNetwork != null) {
            gc.setLineWidth(Math.max(0.7, cellSize * 0.10));
            for (Agent src : aliveById.values()) {
                double sx = (src.getPosition().x() + 0.5) * cellSize;
                double sy = (src.getPosition().y() + 0.5) * cellSize;
                for (Relationship rel : socialNetwork.getOutgoingRelationships(src.getId())) {
                    Agent dst = aliveById.get(rel.getTargetId());
                    if (dst == null) continue;
                    double dx = (dst.getPosition().x() + 0.5) * cellSize;
                    double dy = (dst.getPosition().y() + 0.5) * cellSize;
                    Color edgeColor = rel.getTrust() >= 0.6
                            ? Color.color(0.25, 0.85, 0.55, 0.38)
                            : (rel.getTrust() <= 0.35
                            ? Color.color(0.90, 0.30, 0.30, 0.38)
                            : Color.color(0.85, 0.70, 0.25, 0.28));
                    gc.setStroke(edgeColor);
                    gc.strokeLine(sx, sy, dx, dy);
                }
            }
        }

        if (showAgents) {
            List<Agent> agents = context.getAgents();
            for (Agent agent : agents) {
                if (!agent.isAlive()) {
                    continue;
                }
                double px = agent.getPosition().x() * cellSize;
                double py = agent.getPosition().y() * cellSize;
                double energyRatio = Math.max(0.25, Math.min(1.0, agent.getEnergy() / agent.getMaxEnergy()));

                Color fill;
                if (colorByStrategy) {
                    Color base = colorForStrategy(agent.getStrategyType());
                    fill = base.deriveColor(0.0, 1.0, 0.55 + 0.45 * energyRatio, 0.95);
                } else {
                    fill = Color.color(0.22 + 0.55 * (1.0 - energyRatio), 0.72 * energyRatio + 0.2, 0.96);
                }

                double pad = cellSize * 0.14;
                double size = Math.max(2.5, cellSize - 2 * pad);
                gc.setFill(fill);
                gc.fillOval(px + pad, py + pad, size, size);

                if (agent.isSignalActive() && cellSize >= 5.0) {
                    gc.setStroke(SIGNAL_RING);
                    gc.setLineWidth(Math.max(0.8, cellSize * 0.10));
                    gc.strokeOval(px + pad * 0.6, py + pad * 0.6, cellSize - pad * 1.2, cellSize - pad * 1.2);
                }

                if (selectedAgentId != null && selectedAgentId == agent.getId()) {
                    gc.setStroke(SELECTED_RING);
                    gc.setLineWidth(Math.max(1.5, cellSize * 0.22));
                    gc.strokeOval(px + pad * 0.3, py + pad * 0.3, cellSize - pad * 0.6, cellSize - pad * 0.6);
                }

                if (hoveredAgentId != null && hoveredAgentId == agent.getId()) {
                    double pr = agent.getPerceptionRadius() * cellSize;
                    if (pr > 0) {
                        double cx = px + cellSize * 0.5;
                        double cy = py + cellSize * 0.5;
                        gc.setStroke(Color.web("#58a6ff", 0.32));
                        gc.setLineWidth(1.0);
                        gc.setLineDashes(4.0, 4.0);
                        gc.strokeOval(cx - pr, cy - pr, pr * 2.0, pr * 2.0);
                        gc.setLineDashes((double[]) null);
                    }
                    gc.setStroke(HOVER_RING);
                    gc.setLineWidth(Math.max(1.8, cellSize * 0.24));
                    gc.strokeOval(px + pad * 0.15, py + pad * 0.15, cellSize - pad * 0.3, cellSize - pad * 0.3);
                }
            }
        }

        if (hoveredRelationship != null && showSocial) {
            Agent src = aliveById.get(hoveredRelationship.source().getId());
            Agent dst = aliveById.get(hoveredRelationship.target().getId());
            if (src != null && dst != null) {
                double sx = (src.getPosition().x() + 0.5) * cellSize;
                double sy = (src.getPosition().y() + 0.5) * cellSize;
                double dx = (dst.getPosition().x() + 0.5) * cellSize;
                double dy = (dst.getPosition().y() + 0.5) * cellSize;
                gc.setStroke(HOVER_RING);
                gc.setLineWidth(Math.max(2.2, cellSize * 0.24));
                gc.strokeLine(sx, sy, dx, dy);

                double ringR = Math.max(4.0, cellSize * 0.48);
                gc.strokeOval(sx - ringR, sy - ringR, ringR * 2.0, ringR * 2.0);
                gc.strokeOval(dx - ringR, dy - ringR, ringR * 2.0, ringR * 2.0);
            }
        }

        gc.restore();
    }

    private double computeBaseCellSize(Canvas canvas, World world) {
        double cw = canvas.getWidth() / world.getWidth();
        double ch = canvas.getHeight() / world.getHeight();
        return Math.max(1.0, Math.min(cw, ch));
    }

    private Color terrainColor(Terrain terrain) {
        return switch (terrain) {
            case GRASSLAND -> GRASS_COLOR;
            case FOREST -> FOREST_COLOR;
            case WATER -> WATER_COLOR;
            case HAZARD -> HAZARD_COLOR;
        };
    }
}
