"""Deterministic retrieval and policy models. No LLM, MCP server or ANN engine."""
import unittest, math
from dataclasses import dataclass
@dataclass(frozen=True)
class Doc:
    id:str; tenant:str; authorized:frozenset; vector:tuple; deleted:bool=False
def cosine(a,b):
    if not a or len(a)!=len(b): raise ValueError("dimension")
    dot=sum(x*y for x,y in zip(a,b))
    norm=math.sqrt(sum(x*x for x in a)*sum(y*y for y in b))
    if not norm or not math.isfinite(norm) or not math.isfinite(dot): raise ValueError("invalid vector")
    return dot/norm
def retrieve(docs,tenant,principal,query,k):
    if not 0<k<=100: raise ValueError("k")
    eligible=[d for d in docs if d.tenant==tenant and principal in d.authorized and not d.deleted]
    return [d.id for d in sorted(eligible,key=lambda d:(-cosine(d.vector,query),d.id))[:k]]
@dataclass(frozen=True)
class Action:
    principal:str; tenant:str; scope:str; resource:str; cents:int; operation:str
@dataclass(frozen=True)
class Approval:
    action:Action; expires:int
class Gate:
    def __init__(self):
        # Trusted server-side membership and resource ownership in this toy model.
        self.allowed={("u","A","refund")}
        self.resources={("A","order-1")}
        self.effects={}
    def execute(self, action, approval, now):
        if (action.principal,action.tenant,action.scope) not in self.allowed: return "DENIED"
        if (action.tenant,action.resource) not in self.resources: return "DENIED"
        if action.scope!="refund" or not 0<action.cents<=10_000: return "DENIED"
        if approval is None or approval.action!=action or now>=approval.expires: return "APPROVAL_REQUIRED"
        key=(action.tenant,action.operation)
        if key in self.effects: return "REPLAY" if self.effects[key]==action else "CONFLICT"
        self.effects[key]=action
        return "EXECUTED"
class Tests(unittest.TestCase):
    def setUp(self):
        self.docs=[Doc("public-a","A",frozenset({"u"}),(0.7,0.3)),
                   Doc("secret-b","B",frozenset({"u"}),(1,0)),
                   Doc("other-user","A",frozenset({"v"}),(1,0)),
                   Doc("deleted","A",frozenset({"u"}),(1,0),True),
                   Doc("best-a","A",frozenset({"u"}),(0.9,0.1))]
    def test_exact_cosine_order(self):
        self.assertEqual(retrieve(self.docs,"A","u",(1,0),2),["best-a","public-a"])
    def test_authorization_and_deleted_docs(self):
        ids=retrieve(self.docs,"A","u",(1,0),10)
        self.assertNotIn("secret-b",ids); self.assertNotIn("other-user",ids); self.assertNotIn("deleted",ids)
    def test_invalid_dimension_and_zero_vector(self):
        with self.assertRaises(ValueError): cosine((1,2),(1,))
        with self.assertRaises(ValueError): cosine((0,0),(1,1))
    def test_exact_approval_and_replay(self):
        g=Gate(); a=Action("u","A","refund","order-1",100,"op"); p=Approval(a,10)
        self.assertEqual(g.execute(a,p,0),"EXECUTED")
        self.assertEqual(g.execute(a,p,1),"REPLAY")
        self.assertEqual(len(g.effects),1)
    def test_changed_amount_requires_approval(self):
        g=Gate(); a=Action("u","A","refund","order-1",100,"op")
        b=Action("u","A","refund","order-1",200,"op")
        self.assertEqual(g.execute(b,Approval(a,10),1),"APPROVAL_REQUIRED")
        self.assertFalse(g.effects)
    def test_revocation_expiry_cross_tenant(self):
        g=Gate(); a=Action("u","A","refund","order-1",100,"op"); p=Approval(a,10)
        self.assertEqual(g.execute(a,p,10),"APPROVAL_REQUIRED")
        b=Action("u","B","refund","order-1",100,"op")
        self.assertEqual(g.execute(b,Approval(b,10),1),"DENIED")
        g.allowed.clear()
        self.assertEqual(g.execute(a,p,1),"DENIED"); self.assertFalse(g.effects)
if __name__=="__main__": unittest.main(verbosity=2)
