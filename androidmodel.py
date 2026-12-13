from pathlib import Path
import onnx,shutil,hashlib,json
from onnx import helper,TensorProto
d=Path(__file__).resolve().parent
m=onnx.load(d/'android/onnx8')
g=m.graph
for j,n in enumerate(g.node):
    if n.op_type=='CumSum':
        print(n.name,n.input)
x=next(n.input[0] for n in g.node if n.op_type=='CumSum' and n.name.startswith('/encoder/'))
g.node.append(helper.make_node("Identity",[x],['duration'],name='phoneme_durations'))
g.output.append(helper.make_tensor_value_info('duration',TensorProto.INT64,['tokens_length']))
m.doc_string='Kokoro v1.0 INT8. Expose existing phoneme durations only.'
onnx.checker.check_model(m)
onnx.save(m,d/'android'/'compact.onnx')
