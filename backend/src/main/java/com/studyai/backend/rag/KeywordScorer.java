package com.studyai.backend.rag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 키워드 점수(BM25). 질문의 단어가 조각에 얼마나 들어 있는지 센다.
 *
 * <p>한국어는 "프로세스와", "프로세스는"처럼 단어에 조사가 붙어서, 띄어쓰기로 나눈 단어끼리 비교하면 잘 맞지 않는다.
 * 형태소 분석기는 무겁기 때문에(Render 512MB) 한글은 두 글자씩 잘라(bigram) 비교한다.
 * "호위 효과가" → [호위, 효과, 과가]는 "호위 효과" → [호위, 효과]와 두 개가 겹친다.
 * 영어·숫자는 단어 그대로 쓴다 ("lsof", "8080", "ttl").
 */
public final class KeywordScorer {

    private static final double K1 = 1.2;   // 같은 단어가 여러 번 나올 때 점수가 늘어나는 정도
    private static final double B = 0.75;   // 긴 조각에 불리하게 보정하는 정도

    private KeywordScorer() {
    }

    /** texts 각각의 BM25 점수. 질문 단어가 하나도 없으면 0 */
    public static double[] score(String query, List<String> texts) {
        Set<String> queryTerms = new LinkedHashSet<>(tokenize(query));
        List<Map<String, Integer>> termCounts = new ArrayList<>(texts.size());
        Map<String, Integer> docFreq = new HashMap<>();
        int[] lengths = new int[texts.size()];
        long totalLength = 0;
        for (int i = 0; i < texts.size(); i++) {
            List<String> tokens = tokenize(texts.get(i));
            lengths[i] = tokens.size();
            totalLength += tokens.size();
            Map<String, Integer> counts = new HashMap<>();
            for (String t : tokens) {
                if (queryTerms.contains(t)) counts.merge(t, 1, Integer::sum);
            }
            counts.keySet().forEach(t -> docFreq.merge(t, 1, Integer::sum));
            termCounts.add(counts);
        }

        int n = texts.size();
        double avgLength = n == 0 ? 0 : (double) totalLength / n;
        double[] scores = new double[n];
        for (int i = 0; i < n; i++) {
            double score = 0;
            for (var e : termCounts.get(i).entrySet()) {
                // 여러 조각에 흔히 나오는 단어일수록 가볍게 본다 (IDF)
                double idf = Math.log(1 + (n - docFreq.get(e.getKey()) + 0.5) / (docFreq.get(e.getKey()) + 0.5));
                int tf = e.getValue();
                score += idf * tf * (K1 + 1) / (tf + K1 * (1 - B + B * lengths[i] / avgLength));
            }
            scores[i] = score;
        }
        return scores;
    }

    /** 소문자로 바꾸고 글자·숫자 덩어리로 나눈 뒤, 한글 덩어리는 두 글자씩, 나머지는 덩어리 그대로 */
    static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (word.isEmpty()) continue;
            int start = 0;
            // "http3는", "lsof로"처럼 영어·숫자와 한글이 붙어 있으면 나눠서 처리한다
            for (int i = 1; i <= word.length(); i++) {
                if (i == word.length() || isHangul(word.charAt(i)) != isHangul(word.charAt(start))) {
                    addPiece(tokens, word.substring(start, i));
                    start = i;
                }
            }
        }
        return tokens;
    }

    private static void addPiece(List<String> tokens, String piece) {
        if (!isHangul(piece.charAt(0)) || piece.length() == 1) {
            tokens.add(piece);
            return;
        }
        for (int i = 0; i + 2 <= piece.length(); i++) {
            tokens.add(piece.substring(i, i + 2));
        }
    }

    private static boolean isHangul(char c) {
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HANGUL;
    }
}
