# Heaven fixed dusk QA

2026-12-12 08:44 CST, same existing CE Heaven Gate QA save. NeoForge 21.1.268, CE 6.1.3.1, Iris with Complementary Reimagined r5.10. The client registered Heaven as `angel_cloud_gate:heaven_dusk` in the existing save. Source sets its fixed time to 12500, preserving the generator, standard Overworld sky effects and other dimension type fields while leaving the Overworld and Nether dimension types unchanged.

From a fixed west-facing camera at (6.5,147.5,0.5) in Heaven, the QA game clock was set to 6000 (noon) and 18000 (midnight) in sequence. Both captures showed the sun in the same near-horizon position, golden clouds, and the same dusk palette. Screenshots delivered privately. The game saved all QA dimensions and exited; production save hash unchanged. This tests sky inside Heaven on the named shader pack, not the cross-portal view or cold-open performance. Command repositioning for the sky comparison is not a portal traversal test.
