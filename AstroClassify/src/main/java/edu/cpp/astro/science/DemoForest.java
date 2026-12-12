package edu.cpp.astro.science;

import edu.cpp.astro.science.Spectra.*;
import java.util.*;

// Bootstrap samples, random feature subsets and CART/Gini splits. Seeded for reproducible demos.
public final class DemoForest implements Classifier {
  private record Row(double[] x, int label) {}

  private record Tree(int label, int feature, double cut, Tree left, Tree right) {
    int vote(double[] x) {
      return left == null ? label : (x[feature] < cut ? left : right).vote(x);
    }
  }

  private final List<Tree> forest = new ArrayList<>();

  public DemoForest() {
    var random = new Random(5800);
    var train = new ArrayList<Row>();
    for (int label = 0; label < 3; label++) {
      double[] center = Spectra.features(ReferenceLibrary.curve(label, 0, 0)).vector();
      for (int n = 0; n < 70; n++) {
        double[] x = center.clone();
        for (int j = 0; j < x.length; j++) x[j] += .055 * random.nextGaussian();
        train.add(new Row(x, label));
      }
    }
    for (int i = 0; i < 31; i++) {
      var bag = new ArrayList<Row>();
      for (int n = 0; n < train.size(); n++) bag.add(train.get(random.nextInt(train.size())));
      forest.add(grow(bag, 0, random));
    }
  }

  private static int majority(int[] counts) {
    int best = 0;
    for (int i = 1; i < counts.length; i++) if (counts[i] > counts[best]) best = i;
    return best;
  }

  private static double impurity(int[] counts, int n) {
    double s = n;
    for (int c : counts) s -= ((double) c * c) / n;
    return s;
  }

  private Tree grow(List<Row> rows, int depth, Random rng) {
    int[] total = new int[3];
    for (var r : rows) total[r.label()]++;
    int label = majority(total), n = rows.size();
    var leaf = new Tree(label, -1, 0, null, null);
    if (depth >= 5 || n < 6 || total[label] == n) return leaf;
    int excluded = rng.nextInt(3), bestFeature = -1;
    double best = impurity(total, n), cut = 0;
    for (int feature = 0; feature < 3; feature++) {
      if (feature == excluded) continue;
      final int j = feature;
      var sorted = rows.stream().sorted(Comparator.comparingDouble(r -> r.x()[j])).toList();
      int[] left = new int[3], right = total.clone();
      for (int i = 1; i < n; i++) {
        Row prior = sorted.get(i - 1);
        left[prior.label()]++;
        right[prior.label()]--;
        double a = prior.x()[j], b = sorted.get(i).x()[j];
        if (a == b || i < 2 || n - i < 2) continue;
        double loss = impurity(left, i) + impurity(right, n - i);
        if (loss < best) {
          best = loss;
          bestFeature = j;
          cut = (a + b) / 2;
        }
      }
    }
    if (bestFeature < 0) return leaf;
    var left = new ArrayList<Row>();
    var right = new ArrayList<Row>();
    for (var r : rows) (r.x()[bestFeature] < cut ? left : right).add(r);
    return new Tree(
        label, bestFeature, cut, grow(left, depth + 1, rng), grow(right, depth + 1, rng));
  }

  public Match classify(List<Bin> data, List<Reference> refs) {
    var features = Spectra.features(data);
    int[] votes = new int[3];
    for (var tree : forest) votes[tree.vote(features.vector())]++;
    String label = ReferenceLibrary.TYPES.get(majority(votes));
    var ref = refs.stream().filter(r -> r.type().equals(label)).findFirst().orElseThrow();
    return new Match(
        label, ref.source(), features.distance(Spectra.features(ref.bins())), .15, ref);
  }
}
