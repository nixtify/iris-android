"""Training/prediction core shared by the round runner (same maths as train.py and the app's IntentClassifier)."""
import collections, math
import numpy as np
from scipy.sparse import csr_matrix
from sklearn.linear_model import LogisticRegression
from featurize import features


class Model:
    def __init__(self, rows, C=20.0):
        self.labels = sorted({r[0] for r in rows}); self.li = {l: i for i, l in enumerate(self.labels)}
        docs = [features(r[1]) for r in rows]
        df = collections.Counter()
        for d in docs: df.update(set(d))
        self.vocab = sorted(f for f, c in df.items() if c >= 2); self.idx = {f: i for i, f in enumerate(self.vocab)}
        n = len(docs); self.idf = np.array([math.log((1 + n) / (1 + df[f])) + 1.0 for f in self.vocab])
        X = self._matrix(docs); y = np.array([self.li[r[0]] for r in rows]); w = np.array([r[2] for r in rows])
        self.clf = LogisticRegression(C=C, max_iter=2000); self.clf.fit(X, y, sample_weight=w)

    def _vec(self, feats):
        cnt = collections.Counter(f for f in feats if f in self.idx)
        if not cnt: return {}
        v = {self.idx[f]: (1.0 + math.log(c)) * self.idf[self.idx[f]] for f, c in cnt.items()}
        nm = math.sqrt(sum(x * x for x in v.values()))
        return {k: x / nm for k, x in v.items()}

    def _matrix(self, docs):
        data, ri, ci = [], [], []
        for r, d in enumerate(docs):
            for c, x in self._vec(d).items(): ri.append(r); ci.append(c); data.append(x)
        return csr_matrix((data, (ri, ci)), shape=(len(docs), len(self.vocab)))

    def predict(self, texts):
        P = self.clf.predict_proba(self._matrix([features(t) for t in texts]))
        return [(self.labels[i], float(P[k, i])) for k, i in enumerate(P.argmax(1))]
