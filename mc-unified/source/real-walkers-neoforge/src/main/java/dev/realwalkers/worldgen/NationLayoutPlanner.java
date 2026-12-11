package dev.realwalkers.worldgen;

import java.util.*;

/** Plans regional links on a bounded terrain survey; never edits blocks on its own. */
public final class NationLayoutPlanner {
    private static final int MAX_SURVEY_CELLS = 65_536;
    private static final int CAPITAL_START_ATTEMPTS = 12;
    private static final int[][] NEIGHBORS = {{1,0},{0,1},{-1,0},{0,-1}};
    private NationLayoutPlanner() {}

    public record Cell(int x, int z) {
        Cell add(int dx, int dz) { return new Cell(x + dx, z + dz); }
        double distance(Cell other) { return Math.hypot((double)x - other.x, (double)z - other.z); }
    }
    public record Ground(int elevation, double buildableFraction, boolean dry, boolean clear) {
        public Ground {
            if (!(buildableFraction >= 0 && buildableFraction <= 1)) throw new IllegalArgumentException("invalid buildable fraction");
        }
        boolean walkable() { return dry && clear; }
    }
    public record Rules(int cellSize, int capitals, int towns, int minCapitalGap, int maxCapitalRoad,
                        int minTownGap, int maxTownRoad) {
        public Rules {
            if (cellSize < 5 || cellSize > 64 || capitals < 1 || capitals > 16 || towns < 0 || towns > 48
                || minCapitalGap < cellSize || maxCapitalRoad < minCapitalGap || maxCapitalRoad > 8192
                || minTownGap < cellSize || maxTownRoad < minTownGap || maxTownRoad > maxCapitalRoad) {
                throw new IllegalArgumentException("invalid nation survey rules");
            }
        }
        public static Rules firstRegion() { return new Rules(16, 2, 3, 480, 1500, 128, 560); }
    }
    public record Place(String id, String country, boolean capital, Cell at) {}
    public record Route(String from, String to, List<Cell> waypoints) {
        public Route { waypoints = List.copyOf(waypoints); }
    }
    public record Plan(List<Place> places, List<Route> roads, int missingCapitals, int missingTowns) {
        public Plan { places = List.copyOf(places); roads = List.copyOf(roads); }
        public boolean complete() { return missingCapitals == 0 && missingTowns == 0; }
    }
    public enum LinkLimit { WITHIN_BUDGET, TOO_CLOSE, HORIZONTAL_LIMIT, CLIMB_LIMIT, TERRAIN_COST_LIMIT }
    public record LinkBudget(LinkLimit limit,long horizontalHops,long elevationChange,int maxHops,long minTerrainCost) {}
    public record AlternateCapitalPair(Cell first,Cell second,LinkBudget budget) {}

    /** Necessary bound only, not a physical path or evidence that intermediate chunks exist. */
    public static LinkBudget linkBudget(Cell a,Ground groundA,Cell b,Ground groundB,Rules rules,boolean capital) {
        int min=capital?rules.minCapitalGap:rules.minTownGap;
        int max=capital?rules.maxCapitalRoad:rules.maxTownRoad;
        int hops=max/rules.cellSize, risePerHop=rules.cellSize/5;
        long rise=Math.abs((long)groundA.elevation-groundB.elevation);
        long horizontal=Math.abs((long)a.x-b.x)+Math.abs((long)a.z-b.z);
        if(a.distance(b)*rules.cellSize<min)return new LinkBudget(LinkLimit.TOO_CLOSE,horizontal,rise,hops,-1);
        if(horizontal>hops)return new LinkBudget(LinkLimit.HORIZONTAL_LIMIT,horizontal,rise,hops,-1);
        long minHops=Math.max(horizontal,(rise+risePerHop-1)/risePerHop);
        if((minHops-horizontal)%2!=0)minHops++;
        if(minHops>hops)return new LinkBudget(LinkLimit.CLIMB_LIMIT,horizontal,rise,hops,-1);
        long best=Long.MAX_VALUE;
        for(long n=minHops;n<=hops;n+=2){
            // Evenly distribute net ascent as a lower bound on squared step rises, including detours.
            long q=rise/n,r=rise%n;
            long cost=n*rules.cellSize+2*((n-r)*q*q+r*(q+1)*(q+1));
            best=Math.min(best,cost);
        }
        return new LinkBudget(best>2L*rules.maxCapitalRoad?LinkLimit.TERRAIN_COST_LIMIT:LinkLimit.WITHIN_BUDGET,
            horizontal,rise,hops,best);
    }

    /** Bounded alternate pairs in observed, sufficiently flat land; inspection only, never registration. */
    public static List<AlternateCapitalPair> shortlistCapitalPairs(Map<Cell,Ground> terrain,Rules rules,int maxPairs) {
        if(terrain.size()>MAX_SURVEY_CELLS||maxPairs<1||maxPairs>16)throw new IllegalArgumentException("shortlist budget");
        var ranked=new ArrayList<>(candidates(terrain,true));
        ranked.sort(Comparator.comparingDouble(Candidate::quality).reversed()
            .thenComparingInt(c->c.at.x).thenComparingInt(c->c.at.z));
        var tiles=new HashSet<Cell>();
        var retained=new ArrayList<Candidate>();
        for(var c:ranked){
            if(tiles.add(new Cell(Math.floorDiv(c.at.x,4),Math.floorDiv(c.at.z,4))))retained.add(c);
            if(retained.size()>=96)break;
        }
        var pairs=new ArrayList<AlternateCapitalPair>();
        for(int i=0;i<retained.size();i++) for(int j=i+1;j<retained.size();j++){
            var a=retained.get(i).at;var b=retained.get(j).at;
            var budget=linkBudget(a,terrain.get(a),b,terrain.get(b),rules,true);
            if(budget.limit==LinkLimit.WITHIN_BUDGET)pairs.add(new AlternateCapitalPair(a,b,budget));
        }
        pairs.sort(Comparator.comparingLong(p->p.budget.minTerrainCost));
        return List.copyOf(pairs.subList(0,Math.min(maxPairs,pairs.size())));
    }

    private record Candidate(Cell at, double quality) {}
    private record State(Cell at, int cost, int steps) {}
    private record Tree(Map<Cell, State> reached, Map<Cell, Cell> previous) {}
    private record Choice(Place origin, Candidate site, Tree tree, double value) {}

    public static Plan plan(Map<Cell, Ground> terrain, Cell surveyOrigin, Rules rules, long seed) {
        Objects.requireNonNull(terrain); Objects.requireNonNull(surveyOrigin); Objects.requireNonNull(rules);
        if (terrain.size() > MAX_SURVEY_CELLS) throw new IllegalArgumentException("survey exceeds cap");
        List<Candidate> cities = candidates(terrain, true);
        List<Candidate> villages = candidates(terrain, false);
        if (cities.isEmpty()) return new Plan(List.of(), List.of(), rules.capitals, rules.towns);
        List<Place> places = new ArrayList<>();
        List<Route> roads = new ArrayList<>();
        Map<Cell, Tree> trees = new HashMap<>();
        places.add(firstCapital(terrain,cities,surveyOrigin,rules,seed,trees));
        for (int i = 2; i <= rules.capitals; i++) {
            Choice pick = pick(terrain, cities, places, trees, rules, true, seed);
            if (pick == null) break;
            var capital = new Place("capital_" + i, "nation_" + i, true, pick.site.at);
            connect(places, roads, capital, pick);
        }
        int actualCapitals = places.size();
        for (int i = 1; i <= rules.towns; i++) {
            Choice pick = pick(terrain, villages, places, trees, rules, false, seed);
            if (pick == null) break;
            var town = new Place("town_" + i, pick.origin.country, false, pick.site.at);
            connect(places, roads, town, pick);
        }
        return new Plan(places, roads, rules.capitals - actualCapitals, rules.towns - (places.size() - actualCapitals));
    }

    private static Place firstCapital(Map<Cell, Ground> terrain, List<Candidate> cities, Cell origin,
                                      Rules rules, long seed, Map<Cell, Tree> cache) {
        var ranked = new ArrayList<>(cities);
        ranked.sort(Comparator.comparingDouble((Candidate c) ->
            c.quality * 2 - c.at.distance(origin) / 64 + tie(c.at,seed)).reversed());
        var fallback = new Place("capital_1","nation_1",true,ranked.getFirst().at);
        if (rules.capitals == 1 || ranked.size() == 1) return fallback;
        // Search only one high-ranked anchor per tile. Otherwise a nearby isolated
        // plateau can consume the search budget on virtually identical starts.
        Set<Cell> checkedTiles = new HashSet<>();
        for (Candidate candidate : ranked) {
            var tile = new Cell(Math.floorDiv(candidate.at.x,12),Math.floorDiv(candidate.at.z,12));
            if (!checkedTiles.add(tile)) continue;
            var city = new Place("capital_1","nation_1",true,candidate.at);
            Map<Cell,Tree> trial = new HashMap<>();
            if (pick(terrain,cities,List.of(city),trial,rules,true,seed) != null) {
                cache.putAll(trial);
                return city;
            }
            if (city.equals(fallback)) cache.putAll(trial);
            if (checkedTiles.size() >= CAPITAL_START_ATTEMPTS) break;
        }
        return fallback;
    }

    private static List<Candidate> candidates(Map<Cell, Ground> terrain, boolean city) {
        List<Candidate> result = new ArrayList<>();
        terrain.forEach((cell, ground) -> {
            if (!ground.walkable() || ground.buildableFraction < (city ? .78 : .65)) return;
            double usable = 0;
            int flat = 0;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                Ground near = terrain.get(cell.add(x,z));
                if (near != null && near.walkable() && Math.abs(near.elevation - ground.elevation) <= (city ? 6 : 9)) {
                    usable += near.buildableFraction;
                    flat++;
                }
            }
            if (flat >= (city ? 8 : 5)) result.add(new Candidate(cell, usable / 9 + ground.buildableFraction));
        });
        result.sort(Comparator.comparingInt((Candidate c) -> c.at.x).thenComparingInt(c -> c.at.z));
        return result;
    }

    private static double tie(Cell c, long seed) {
        long h = seed ^ ((long)c.x * -7046029254386353131L) ^ ((long)c.z * -4658895280553007687L);
        h ^= h >>> 30;
        h *= -4658895280553007687L;
        return (h >>> 53) / 2048d * .005;
    }

    private static Choice pick(Map<Cell, Ground> terrain, List<Candidate> candidates, List<Place> places,
                               Map<Cell, Tree> trees, Rules rules, boolean capital, long seed) {
        Choice best = null;
        int min = capital ? rules.minCapitalGap : rules.minTownGap;
        int max = capital ? rules.maxCapitalRoad : rules.maxTownRoad;
        for (Place parent : places) {
            if (!parent.capital) continue;
            Tree tree = trees.computeIfAbsent(parent.at, c -> routeTree(terrain, c, rules));
            long townCount = places.stream().filter(p -> !p.capital && p.country.equals(parent.country)).count();
            for (Candidate site : candidates) {
                double gap = parent.at.distance(site.at) * rules.cellSize;
                if (gap < min || gap > max || places.stream().anyMatch(p ->
                    p.at.distance(site.at) * rules.cellSize < min)) continue;
                State via = tree.reached.get(site.at);
                if (via == null || via.steps * rules.cellSize > max) continue;
                double desired = min + (max - min) * (capital ? .35 : .26);
                double length = via.steps * rules.cellSize;
                double score = site.quality * 1.7 - Math.abs(length - desired) / max -
                    (via.cost - length) / (2 * max) - (capital ? 0 : townCount * .5) + tie(site.at, seed);
                if (best == null || score > best.value) best = new Choice(parent, site, tree, score);
            }
        }
        return best;
    }

    private static Tree routeTree(Map<Cell, Ground> terrain, Cell origin, Rules rules) {
        Map<Cell, State> reached = new HashMap<>();
        Map<Cell, Cell> previous = new HashMap<>();
        PriorityQueue<State> queue = new PriorityQueue<>(Comparator.comparingInt(State::cost)
            .thenComparingInt(v -> v.at.x).thenComparingInt(v -> v.at.z));
        State start = new State(origin,0,0);
        reached.put(origin,start); queue.add(start);
        int cap = rules.maxCapitalRoad * 2;
        int maxRise = rules.cellSize / 5;
        while (!queue.isEmpty()) {
            State state = queue.remove();
            if (state != reached.get(state.at)) continue;
            if ((state.steps + 1) * rules.cellSize > rules.maxCapitalRoad) continue;
            Ground current = terrain.get(state.at);
            for (int[] offset : NEIGHBORS) {
                Cell next = state.at.add(offset[0],offset[1]);
                Ground floor = terrain.get(next);
                if (floor == null || !floor.walkable()) continue;
                int rise = Math.abs(floor.elevation - current.elevation);
                if (rise > maxRise) continue;
                int cost = state.cost + rules.cellSize + rise * rise * 2;
                State old = reached.get(next);
                if (cost > cap || old != null && old.cost <= cost) continue;
                State candidate = new State(next,cost,state.steps + 1);
                reached.put(next,candidate); previous.put(next,state.at); queue.add(candidate);
            }
        }
        return new Tree(reached, previous);
    }

    private static void connect(List<Place> places, List<Route> roads, Place next, Choice pick) {
        List<Cell> route = new ArrayList<>();
        for (Cell c = next.at; c != null; c = pick.tree.previous.get(c)) route.add(c);
        Collections.reverse(route);
        if (route.isEmpty() || !route.getFirst().equals(pick.origin.at)) throw new IllegalStateException("disconnected route");
        roads.add(new Route(pick.origin.id,next.id,route));
        places.add(next);
    }
}
