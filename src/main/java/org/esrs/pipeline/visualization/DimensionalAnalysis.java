package org.esrs.pipeline.visualization;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class DimensionalAnalysis {
    private static final String ARCROLE = "http://xbrl.org/int/dim/arcrole/";

    private final Map<String, Set<String>> primariesAllByCube = new TreeMap<>();
    private final Map<String, Set<String>> primariesNotAllByCube = new TreeMap<>();
    private final Map<String, Set<String>> dimensionsByCube = new TreeMap<>();
    private final Map<String, Set<String>> domainsByDimension = new TreeMap<>();
    private final Map<String, Set<String>> membersByDomain = new TreeMap<>();
    private final Map<String, Set<String>> defaultsByDimension = new TreeMap<>();
    private int relationCount;

    void acceptArc(String source, String target, String arcrole) {
        switch (arcrole) {
            case ARCROLE + "all" -> primariesAllByCube.computeIfAbsent(target, key -> new TreeSet<>()).add(source);
            case ARCROLE + "notAll" -> primariesNotAllByCube.computeIfAbsent(target, key -> new TreeSet<>()).add(source);
            case ARCROLE + "hypercube-dimension" -> dimensionsByCube.computeIfAbsent(source, key -> new TreeSet<>()).add(target);
            case ARCROLE + "dimension-domain" -> domainsByDimension.computeIfAbsent(source, key -> new TreeSet<>()).add(target);
            case ARCROLE + "domain-member" -> membersByDomain.computeIfAbsent(source, key -> new TreeSet<>()).add(target);
            case ARCROLE + "dimension-default" -> defaultsByDimension.computeIfAbsent(source, key -> new TreeSet<>()).add(target);
            default -> {
                return;
            }
        }
        relationCount++;
    }

    HypercubeMetadata hypercubeMetadata() {
        Set<String> cubeNames = new TreeSet<>();
        cubeNames.addAll(primariesAllByCube.keySet());
        cubeNames.addAll(primariesNotAllByCube.keySet());
        cubeNames.addAll(dimensionsByCube.keySet());

        List<HypercubeCube> cubes = new ArrayList<>();
        for (String cube : cubeNames) {
            List<String> allPrimaries = new ArrayList<>(primariesAllByCube.getOrDefault(cube, Set.of()));
            List<String> notAllPrimaries = new ArrayList<>(primariesNotAllByCube.getOrDefault(cube, Set.of()));
            List<String> dimensions = new ArrayList<>(dimensionsByCube.getOrDefault(cube, Set.of()));

            Map<String, List<String>> domainsPerDimension = new LinkedHashMap<>();
            Map<String, List<String>> defaultsPerDimension = new LinkedHashMap<>();
            Map<String, List<String>> membersPerDomain = new LinkedHashMap<>();

            for (String dimension : dimensions) {
                List<String> domains = new ArrayList<>(domainsByDimension.getOrDefault(dimension, Set.of()));
                domainsPerDimension.put(dimension, domains);
                defaultsPerDimension.put(dimension, new ArrayList<>(defaultsByDimension.getOrDefault(dimension, Set.of())));
                for (String domain : domains) {
                    membersPerDomain.put(domain, new ArrayList<>(membersByDomain.getOrDefault(domain, Set.of())));
                }
            }

            cubes.add(new HypercubeCube(cube, allPrimaries, notAllPrimaries, dimensions, domainsPerDimension, defaultsPerDimension, membersPerDomain));
        }
        return new HypercubeMetadata(cubes, relationCount);
    }

    Map<String, List<String>> transitiveDomainMembers() {
        Map<String, List<String>> result = new TreeMap<>();
        for (var entry : membersByDomain.entrySet()) {
            Set<String> visited = new TreeSet<>();
            List<String> stack = new ArrayList<>(entry.getValue());
            while (!stack.isEmpty()) {
                String member = stack.remove(stack.size() - 1);
                if (visited.add(member)) {
                    stack.addAll(membersByDomain.getOrDefault(member, Set.of()));
                }
            }
            result.put(entry.getKey(), new ArrayList<>(visited));
        }
        return result;
    }

    record HypercubeCube(String cube,
                         List<String> primaryItemsAll,
                         List<String> primaryItemsNotAll,
                         List<String> dimensions,
                         Map<String, List<String>> domainsPerDimension,
                         Map<String, List<String>> defaultsPerDimension,
                         Map<String, List<String>> membersPerDomain) {
    }

    record HypercubeMetadata(List<HypercubeCube> cubes, int relationCount) {
    }
}
