import json, os, sys, torch, torch.nn as nn
from transformers import BertConfig, BertModel
sys.path.insert(0, os.path.dirname(__file__))
from spec import HEADS, OPS
from tok import Unigram, norm
from features import compose

BASE = os.path.join(os.path.dirname(__file__), "base")
MAX_CTX, MAX_UTT = 52, 28


def encode(tok: Unigram, ctx: dict, text: str):
    c, u = compose(ctx, text)
    ci = tok.encode(c)[:MAX_CTX]; ui = tok.encode(u)[:MAX_UTT]
    return [0] + ci + [2, 2] + ui + [2], 1 + len(ci) + 2   # ids, index where the utterance starts


class IrisBrain(nn.Module):
    def __init__(self, n_pieces, acts, pretrained=True, layers=6):
        super().__init__()
        cfg = BertConfig(vocab_size=n_pieces, hidden_size=384, num_hidden_layers=layers, num_attention_heads=12, intermediate_size=1536, max_position_embeddings=512, type_vocab_size=2, pad_token_id=1)
        self.enc = BertModel(cfg, add_pooling_layer=False)
        if pretrained:
            sd = torch.load(os.path.join(BASE, "base.pt"), map_location="cpu")
            sd = {k: v for k, v in sd.items() if not k.startswith("pooler")}
            print(self.enc.load_state_dict(sd, strict=False))
        self.acts = acts
        self.drop = nn.Dropout(0.1)
        self.act = nn.Linear(768, len(acts))
        self.heads = nn.ModuleDict({k: nn.Linear(768, len(v)) for k, v in HEADS.items()})

    def forward(self, ids, mask, ustart=None):
        h = self.enc(input_ids=ids, attention_mask=mask).last_hidden_state
        # CLS + mean over the utterance tokens (everything after the context)
        if ustart is None: um = mask.float()
        else:
            pos = torch.arange(ids.shape[1], device=ids.device)[None, :]
            um = ((pos >= ustart[:, None]) & (mask > 0)).float()
        mean = (h * um[..., None]).sum(1) / um.sum(1, keepdim=True).clamp(min=1)
        z = self.drop(torch.cat([h[:, 0], mean], -1))
        return self.act(z), {k: l(z) for k, l in self.heads.items()}


class Flat(nn.Module):
    """For export: one tensor [act logits | head logits ...]; the app slices it with the offsets in meta.json. ustart marks where the utterance begins."""
    def __init__(self, m): super().__init__(); self.m = m
    def forward(self, ids, mask, ustart):
        a, hs = self.m(ids, mask, ustart)
        return torch.cat([a] + [hs[k] for k in HEADS], -1)
