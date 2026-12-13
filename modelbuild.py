from pathlib import Path
import onnx,numpy as np,shutil,json
from onnx import helper,TensorProto
d=Path(__file__).resolve().parent
m=onnx.load(d.parent/'kokoro-v1.0.onnx')
g=m.graph
assert any(n.output[0]=='/encoder/Gather_output_0' for n in g.node)
g.node.append(helper.make_node("Identity",['/encoder/Gather_output_0'],['duration'],name='phoneme_durations'))
g.output.append(helper.make_tensor_value_info("duration",TensorProto.INT64,['tokens_length']))
m.doc_string='Kokoro v1.0. Expose existing phoneme durations. No model weight changes.'
onnx.checker.check_model(m)
onnx.save(m,d/'model'/'read.onnx')
with np.load(d.parent/'voices-v1.0.bin') as voices:np.savez(d/'model'/'us.npz',fast=voices['af_heart'],slow=voices['am_michael'])
vocab=json.loads((d.parent/'env/Lib/site-packages/kokoro_onnx/config.json').read_text(encoding='utf8'))['vocab']
(d/'model/vocab.json').write_text(json.dumps(vocab),encoding='utf8')

