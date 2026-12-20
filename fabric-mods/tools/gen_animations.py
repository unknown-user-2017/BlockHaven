#!/usr/bin/env python3
"""
Генератор анимаций Heartbound -> heartbound/src/main/resources/assets/heartbound/animations/*.json

Углы — в градусах в системе Minecraft:
  руки:  pitch -90 = вытянута вперёд, -180 = вверх, +30 = назад;
         yaw: правая рука минус = внутрь (к центру), левая плюс = внутрь;
         roll: правая плюс = в сторону (наружу), левая минус = наружу.
  голова: pitch + = вниз, yaw + = поворот вправо, roll + = наклон влево.
  ноги:  pitch - = вперёд, + = назад.
  root (всё тело): pitch + = наклон вперёд, yaw + = поворот вправо, roll + = наклон вправо;
                   position [x вправо, y вверх, z вперёд] в пикселях (1 блок = 16).
Партнёр (игрок) — клип "<имя>.partner", стоит лицом к спутнику (или как указано в Anim.Layout).
Запуск: python3 tools/gen_animations.py
"""
import json
import math
import os

OUT = os.path.join(os.path.dirname(__file__), "..", "heartbound", "src", "main", "resources",
                   "assets", "heartbound", "animations")

Z = [0, 0, 0]


def keys(*pairs, ease=None):
    """keys(0, [..], 0.5, [..]) -> {"0": [..], "0.5": [..]}; ease применяется ко всем ключам кроме первого."""
    d = {}
    for i in range(0, len(pairs), 2):
        t, v = pairs[i], pairs[i + 1]
        if isinstance(v, tuple):  # ([x,y,z], "ease")
            d[fmt(t)] = {"value": v[0], "ease": v[1]}
        elif ease and i > 0:
            d[fmt(t)] = {"value": v, "ease": ease}
        else:
            d[fmt(t)] = v
    return d


def fmt(t):
    s = ("%.3f" % t).rstrip("0").rstrip(".")
    return s if s else "0"


def osc(t0, t1, period, a, b, start=None, end=None, ease=None):
    """Колебание между a и b с периодом period на отрезке [t0, t1]; start/end — значения на краях."""
    out = []
    if start is not None:
        out += [t0, start]
    t = t0 + (period / 2 if start is not None else 0)
    flip = False
    while t < t1 - 1e-6:
        out += [t, a if not flip else b]
        flip = not flip
        t += period / 2
    if end is not None:
        out += [t1, end]
    return keys(*out, ease=ease)


def hold(t_in, v, t_out, t_end=None, t0=0.0, base=Z, ease=None):
    """Прийти из base в v к t_in, держать до t_out, вернуться в base к t_end."""
    p = [t0, base, t_in, v, t_out, v]
    if t_end is not None:
        p += [t_end, base]
    return keys(*p, ease=ease)


def clip(length, bones, loop=False, override=(), blend=0.25, pivot=None, **extra):
    c = {"length": round(length, 3), "loop": loop, "blend": blend, "bones": bones}
    if override:
        c["override"] = list(override)
    if pivot:
        c["pivot"] = pivot
    c.update(extra)
    return c


def neg(v):
    return [-v[0], -v[1], -v[2]]


def mirror_rot(track):
    """Для партнёра, стоящего лицом: наклоны вбок (roll) и сдвиг x — в обратную сторону."""
    out = {}
    for t, v in track.items():
        if isinstance(v, dict):
            out[t] = {"value": [v["value"][0], v["value"][1], -v["value"][2]], **{k: x for k, x in v.items() if k != "value"}}
        else:
            out[t] = [v[0], v[1], -v[2]]
    return out


def mirror_pos(track):
    out = {}
    for t, v in track.items():
        if isinstance(v, dict):
            out[t] = {"value": [-v["value"][0], v["value"][1], v["value"][2]], **{k: x for k, x in v.items() if k != "value"}}
        else:
            out[t] = [-v[0], v[1], v[2]]
    return out


ARMS = ("rightArm", "leftArm")
ARMS_HEAD = ("rightArm", "leftArm", "head")
ALL = ("rightArm", "leftArm", "head", "rightLeg", "leftLeg", "body")

romance = {}
playful = {}
solo = {}
idle = {}

# ---------------------------------------------------------------- ОБЪЯТИЯ (4 с, 0.66 блока)
sway = keys(0, Z, 0.6, Z, 1.2, [0, 0, -3], 2.0, [0, 0, 3], 2.8, [0, 0, -2.5], 3.4, Z)
romance["hug"] = clip(4.0, {
    "root": {"position": hold(0.6, [0, 0, 1.0], 3.4, 4.0), "rotation": {
        **keys(0, Z, 0.6, [5, 0, 0], 1.2, [5, 0, -3], 2.0, [6, 0, 3], 2.8, [5, 0, -2.5], 3.4, [4, 0, 0], 4.0, Z)}},
    "rightArm": {"rotation": keys(0, Z, 0.55, [-78, -40, 0], 1.6, [-82, -44, 0], 2.4, [-80, -42, 0], 3.4, [-76, -38, 0], 3.9, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.6, [-66, 36, 0], 1.6, [-70, 40, 0], 2.4, [-68, 38, 0], 3.4, [-64, 34, 0], 3.9, Z)},
    "head": {"rotation": keys(0, Z, 0.6, [12, -32, 9], 2.0, [14, -34, 11], 3.3, [12, -30, 9], 3.9, Z),
             "position": hold(0.6, [-1.2, 0, 0.5], 3.3, 3.9)},
    "leftLeg": {"rotation": keys(0, Z, 0.7, Z, 1.0, [32, 0, 0], 2.8, [30, 0, 0], 3.2, Z)},
}, override=ARMS_HEAD, blend=0.3)
romance["hug.partner"] = clip(4.0, {
    "root": {"position": hold(0.6, [0, 0, 1.0], 3.4, 4.0), "rotation": {
        **keys(0, Z, 0.6, [5, 0, 0], 1.2, [5, 0, 3], 2.0, [6, 0, -3], 2.8, [5, 0, 2.5], 3.4, [4, 0, 0], 4.0, Z)}},
    "rightArm": {"rotation": keys(0, Z, 0.6, [-62, -34, 0], 1.6, [-66, -38, 0], 2.4, [-64, -36, 0], 3.4, [-60, -32, 0], 3.9, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.55, [-84, 40, 0], 1.6, [-88, 44, 0], 2.4, [-86, 42, 0], 3.4, [-82, 38, 0], 3.9, Z)},
    "head": {"rotation": keys(0, Z, 0.6, [10, -30, 8], 2.0, [12, -32, 9], 3.3, [10, -28, 8], 3.9, Z),
             "position": hold(0.6, [-1.2, 0, 0.5], 3.3, 3.9)},
}, override=ARMS_HEAD, blend=0.3)

# ---------------------------------------------------------------- ОБЪЯТИЯ СО СПИНЫ (спутник сзади игрока)
romance["hug_behind"] = clip(4.0, {
    "root": {"position": hold(0.5, [0, 0.4, 1.2], 3.4, 4.0), "rotation": hold(0.5, [6, 0, 0], 3.4, 4.0)},
    "rightArm": {"rotation": keys(0, Z, 0.5, [-70, -55, 0], 2.0, [-72, -58, 0], 3.5, [-70, -55, 0], 3.95, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, [-64, 55, 0], 2.0, [-66, 58, 0], 3.5, [-64, 55, 0], 3.95, Z)},
    "head": {"rotation": keys(0, Z, 0.5, [8, 25, -10], 1.8, [10, 28, -12], 3.4, [8, 25, -10], 3.95, Z),
             "position": hold(0.5, [1.5, 0, 1.0], 3.4, 3.95)},
}, override=ARMS_HEAD, blend=0.3)
romance["hug_behind.partner"] = clip(4.0, {
    "rightArm": {"rotation": keys(0, Z, 0.8, [-40, -30, 0], 3.4, [-40, -30, 0], 3.9, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [-40, 30, 0], 3.4, [-40, 30, 0], 3.9, Z)},
    "head": {"rotation": keys(0, Z, 0.9, [-5, 25, -6], 3.3, [-5, 25, -6], 3.9, Z)},
}, override=ARMS_HEAD, blend=0.3)

# ---------------------------------------------------------------- ПОЦЕЛУЙ (4.5 с, 0.78 блока)
romance["kiss"] = clip(4.5, {
    "root": {"rotation": keys(0, Z, 0.8, [3, 0, 0], 1.3, [4, 0, 0], 3.2, [4, 0, 0], 3.6, [-2, 0, 0], 4.5, Z),
             "position": keys(0, Z, 0.9, [0, 0.8, 0], 3.2, [0, 0.8, 0], 3.6, [0, 0, -0.5], 4.5, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.7, [-112, -26, 0], 2.0, [-115, -28, 0], 3.2, [-112, -26, 0],
                                  3.6, [-128, -42, 0], 4.2, [-30, -10, 0], 4.5, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.75, [-108, 26, 0], 2.0, [-111, 28, 0], 3.2, [-108, 26, 0],
                                 3.6, [-128, 42, 0], 4.2, [-30, 10, 0], 4.5, Z)},
    "head": {"rotation": keys(0, Z, 0.8, [-4, 0, 6], 1.3, [0, -6, 13], 3.0, [0, -6, 13], 3.6, [22, 0, 4], 4.3, [10, 0, 0], 4.5, Z),
             "position": keys(0, Z, 1.0, [0, 0, 0.4], 1.3, [0, 0, 0.9], 3.0, [0, 0, 0.9], 3.5, Z)},
    "leftLeg": {"rotation": keys(0, Z, 1.1, Z, 1.5, [42, 0, 0], 3.0, [40, 0, 0], 3.4, Z)},
}, override=ARMS_HEAD, blend=0.3)
romance["kiss.partner"] = clip(4.5, {
    "root": {"rotation": keys(0, Z, 0.9, [3, 0, 0], 1.3, [4, 0, 0], 3.2, [4, 0, 0], 3.7, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.8, [-50, -38, 0], 2.2, [-54, -40, 0], 3.3, [-50, -38, 0], 4.2, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.85, [-50, 38, 0], 2.2, [-54, 40, 0], 3.3, [-50, 38, 0], 4.2, Z)},
    "head": {"rotation": keys(0, Z, 0.9, [2, 0, 6], 1.3, [3, -6, 13], 3.1, [3, -6, 13], 3.8, [0, 0, 0], 4.5, Z),
             "position": keys(0, Z, 1.0, [0, 0, 0.4], 1.3, [0, 0, 0.9], 3.0, [0, 0, 0.9], 3.6, Z)},
}, override=ARMS_HEAD, blend=0.3)

# ---------------------------------------------------------------- ПОЦЕЛУЙ В ЩЁЧКУ (3.2 с)
romance["cheek_kiss"] = clip(3.2, {
    "root": {"rotation": keys(0, Z, 0.6, [5, 0, 0], 1.3, [5, 0, 0], 1.7, [-3, 0, 0], 2.6, Z),
             "position": keys(0, Z, 0.6, [0, 1.0, 1.0], 1.3, [0, 1.0, 1.0], 1.7, [0, 0, -1.0], 2.8, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.5, [-105, -24, 0], 1.3, [-105, -24, 0], 1.8, [-135, -45, 0], 2.7, [-130, -42, 0], 3.1, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, [25, 10, -5], 1.3, [25, 10, -5], 1.8, [-135, 45, 0], 2.7, [-130, 42, 0], 3.1, Z)},
    "head": {"rotation": keys(0, Z, 0.6, [0, -34, 6], 1.3, [0, -36, 8], 1.8, [24, 0, 0], 2.7, [20, 0, 4], 3.2, Z),
             "position": keys(0, Z, 0.6, [-1.6, 0, 1.0], 1.3, [-1.6, 0, 1.0], 1.8, Z)},
    "leftLeg": {"rotation": keys(0, Z, 0.5, [30, 0, 0], 1.3, [30, 0, 0], 1.7, Z)},
}, override=ARMS_HEAD)
romance["cheek_kiss.partner"] = clip(3.2, {
    "head": {"rotation": keys(0, Z, 0.5, [0, 14, 0], 1.3, [0, 14, 0], 1.8, [6, 0, -5], 3.2, Z)},
    "rightArm": {"rotation": keys(0, Z, 1.4, Z, 1.9, [-148, -38, 0], 2.7, [-146, -36, 0], 3.2, Z)},
}, override=ARMS_HEAD)

# ---------------------------------------------------------------- ЗА РУКУ (повтор, 6 с)
romance["hold"] = clip(6.0, {
    "leftArm": {"rotation": keys(0, [-8, 0, -24], 1.5, [6, 0, -22], 3.0, [-8, 0, -24], 4.5, [6, 0, -22], 6.0, [-8, 0, -24])},
    "head": {"rotation": keys(0, Z, 1.6, Z, 2.2, [0, -26, 4], 3.4, [0, -24, 4], 4.0, Z, 6.0, Z)},
}, loop=True, override=("leftArm",), blend=0.4)
romance["hold.partner"] = clip(6.0, {
    "rightArm": {"rotation": keys(0, [-8, 0, 24], 1.5, [6, 0, 22], 3.0, [-8, 0, 24], 4.5, [6, 0, 22], 6.0, [-8, 0, 24])},
}, loop=True, override=("rightArm",), blend=0.4)

# ---------------------------------------------------------------- РУКОПОЖАТИЕ (2.7 с, 0.95)
shake = osc(0.7, 2.0, 0.26, [-52, -28, 0], [-70, -28, 0], start=[-60, -28, 0], end=[-60, -28, 0])
shake_full = {"0": Z, "0.5": [-60, -28, 0], **shake, "2.5": Z}
romance["handshake"] = clip(2.7, {
    "rightArm": {"rotation": shake_full},
    "head": {"rotation": keys(0, Z, 0.5, [10, 0, 0], 0.9, [3, 0, 0], 2.0, [3, 0, 0], 2.4, [12, 0, 0], 2.7, Z)},
    "root": {"rotation": keys(0, Z, 0.5, [3, 0, 0], 2.0, [3, 0, 0], 2.4, [7, 0, 0], 2.7, Z)},
}, override=("rightArm", "head"))
romance["handshake.partner"] = clip(2.7, {
    "rightArm": {"rotation": shake_full},
    "head": {"rotation": keys(0, Z, 0.6, [8, 0, 0], 1.0, [2, 0, 0], 2.7, Z)},
    "root": {"rotation": keys(0, Z, 0.5, [3, 0, 0], 2.0, [3, 0, 0], 2.7, Z)},
}, override=("rightArm", "head"))

# ---------------------------------------------------------------- ПОГЛАДИТЬ ПО ГОЛОВЕ (3.5 с, 0.72)
pat_arm = {"0": Z, "0.5": [-150, -12, 0], **osc(0.6, 2.6, 0.36, [-138, -12, 0], [-152, -12, 0]), "2.9": [-150, -12, 0], "3.4": Z}
romance["pat.partner"] = clip(3.5, {
    "rightArm": {"rotation": pat_arm},
    "root": {"rotation": hold(0.5, [5, 0, 0], 2.8, 3.4)},
    "head": {"rotation": hold(0.5, [16, 0, 0], 2.8, 3.4)},
}, override=("rightArm", "head"))
romance["pat"] = clip(3.5, {
    "head": {"rotation": {"0": Z, "0.5": [22, 0, 0], **osc(0.6, 2.6, 0.36, [24, 0, 7], [20, 0, -7]), "2.9": [-12, 0, 0], "3.4": Z}},
    "rightArm": {"rotation": keys(0, Z, 0.5, [-32, -38, 0], 2.7, [-32, -38, 0], 3.0, [-150, 0, 20], 3.4, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, [-32, 38, 0], 2.7, [-32, 38, 0], 3.0, [-150, 0, -20], 3.4, Z)},
    "root": {"position": keys(0, Z, 0.5, [0, -0.7, 0], 2.7, [0, -0.7, 0], 3.0, [0, 1.6, 0], 3.2, Z),
             "rotation": osc(0.6, 2.6, 0.72, [0, 0, 2], [0, 0, -2], start=Z, end=Z)},
}, override=ARMS_HEAD)

# ---------------------------------------------------------------- ТАНЕЦ ВДВОЁМ (11 с, 0.58), вращение вокруг середины
SD = 11.0
sd_pivot = [0, 0, 4.6]
sway_roll = osc(0.8, 10.0, 2.4, [0, 0, 3], [0, 0, -3])
sd_yaw = keys(0, Z, 1.0, Z, 9.6, ([0, 300, 0], "linear"), 10.3, [0, 300, 0], 11.0, [0, 300, 0])
sd_root_c = {}
# соединяем вращение и покачивание: yaw идёт по своим ключам, roll — по своим — делаем общий трек
times = sorted(set([0, 0.8, 1.0, 9.6, 10.0, 10.3, 10.6, 11.0] + [round(0.8 + i * 0.6, 2) for i in range(16)]))
def yaw_at(t):
    if t <= 1.0:
        return 0
    if t >= 9.6:
        return 300
    return 300 * (t - 1.0) / 8.6
def roll_at(t):
    if t < 0.8 or t > 10.0:
        return 0
    return 3 * math.sin((t - 0.8) / 2.4 * 2 * math.pi)
dip_c = {10.0: 0, 10.3: -16, 10.6: -16, 11.0: 0}
dip_p = {10.0: 0, 10.3: 8, 10.6: 8, 11.0: 0}
rc, rp = {}, {}
for t in times:
    rc[fmt(t)] = [round(dip_c.get(t, 0), 2), round(yaw_at(t), 2), round(roll_at(t), 2)]
    rp[fmt(t)] = [round(dip_p.get(t, 0), 2), round(yaw_at(t), 2), round(-roll_at(t), 2)]
romance["slow_dance"] = clip(SD, {
    "root": {"rotation": rc},
    "rightArm": {"rotation": keys(0, Z, 0.8, [-128, -30, 0], 9.8, [-128, -30, 0], 10.3, [-150, -10, 25], 10.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [-128, 30, 0], 9.8, [-128, 30, 0], 10.3, [-150, 10, -25], 10.8, Z)},
    "head": {"rotation": keys(0, Z, 0.8, [-6, 0, 5], 4.0, [-6, 0, 5], 4.8, [6, -38, 13], 7.6, [6, -38, 13], 8.4, [-6, 0, 5],
                               10.3, [-14, 0, 0], 11.0, Z),
             "position": keys(0, Z, 4.0, Z, 4.8, [-1.2, 0, 0.8], 7.6, [-1.2, 0, 0.8], 8.4, Z)},
    "rightLeg": {"rotation": osc(1.4, 9.6, 2.4, [-6, 0, 0], [4, 0, 0], start=Z, end=Z)},
    "leftLeg": {"rotation": {**osc(1.4, 9.6, 2.4, [4, 0, 0], [-6, 0, 0], start=Z, end=Z), "10.3": [-30, 0, 0], "10.9": [0, 0, 0]}},
}, override=ARMS_HEAD, pivot=sd_pivot, blend=0.5)
romance["slow_dance.partner"] = clip(SD, {
    "root": {"rotation": rp},
    "rightArm": {"rotation": keys(0, Z, 0.8, [-52, -40, 0], 9.8, [-52, -40, 0], 10.3, [-70, -45, 0], 10.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [-52, 40, 0], 9.8, [-52, 40, 0], 10.3, [-70, 45, 0], 10.8, Z)},
    "head": {"rotation": keys(0, Z, 0.8, [6, 0, -4], 4.0, [6, 0, -4], 4.8, [10, -20, -8], 7.6, [10, -20, -8], 8.4, [6, 0, -4],
                               10.3, [14, 0, 0], 11.0, Z)},
    "rightLeg": {"rotation": osc(1.4, 9.6, 2.4, [4, 0, 0], [-6, 0, 0], start=Z, end=Z)},
    "leftLeg": {"rotation": osc(1.4, 9.6, 2.4, [-6, 0, 0], [4, 0, 0], start=Z, end=Z)},
}, override=ARMS_HEAD, pivot=sd_pivot, blend=0.5)

# ---------------------------------------------------------------- ЗВЁЗДЫ (13 с): лежат рядом, спутник справа
LIE = [-90, 0, 0]
lie_rot_c = keys(0, Z, 0.4, [8, 0, 0], 1.4, LIE, 11.6, LIE, 12.6, [8, 0, 0], 13.0, Z)
lie_pos = keys(0, Z, 1.4, [0, -10, 0], 11.6, [0, -10, 0], 12.6, Z)
romance["stargaze"] = clip(13.0, {
    "root": {"rotation": lie_rot_c, "position": lie_pos},
    "rightArm": {"rotation": keys(0, Z, 1.6, [-165, -30, 0], 11.4, [-165, -30, 0], 12.4, Z)},
    "leftArm": {"rotation": keys(0, Z, 1.6, [0, 0, -18], 3.0, [0, 0, -24], 11.4, [0, 0, -24], 12.4, Z)},
    "head": {"rotation": keys(0, Z, 1.6, Z, 6.0, Z, 6.6, [0, -50, 0], 8.4, [0, -50, 0], 9.0, Z, 13.0, Z)},
    "rightLeg": {"rotation": keys(0, Z, 1.6, [0, 8, 3], 11.4, [0, 8, 3], 12.4, Z)},
    "leftLeg": {"rotation": keys(0, Z, 1.6, [0, -8, 0], 11.4, [0, -8, 0], 12.4, Z)},
}, override=ALL, pivot=[0, 12, 0], blend=0.2)
romance["stargaze.partner"] = clip(13.0, {
    "root": {"rotation": lie_rot_c, "position": lie_pos},
    "leftArm": {"rotation": keys(0, Z, 1.6, [-165, 30, 0], 11.4, [-165, 30, 0], 12.4, Z)},
    "rightArm": {"rotation": keys(0, Z, 1.6, [0, 0, 18], 3.0, [0, 0, 24], 11.4, [0, 0, 24], 12.4, Z)},
    "head": {"rotation": keys(0, Z, 1.6, Z, 6.3, Z, 6.9, [0, 50, 0], 8.7, [0, 50, 0], 9.3, Z, 13.0, Z)},
    "rightLeg": {"rotation": keys(0, Z, 1.6, [0, 6, 0], 11.4, [0, 6, 0], 12.4, Z)},
    "leftLeg": {"rotation": keys(0, Z, 1.6, [0, -6, -3], 11.4, [0, -6, -3], 12.4, Z)},
}, override=ALL, pivot=[0, 12, 0], blend=0.2)

# ---------------------------------------------------------------- ПОСИДЕТЬ РЯДОМ (12 с), спутник справа
SIT = [0, -10, 0]
sit_pos = keys(0, Z, 0.8, SIT, 11.0, SIT, 11.8, Z)
romance["sit_together"] = clip(12.0, {
    "root": {"position": sit_pos, "rotation": keys(0, Z, 2.0, Z, 2.8, [0, 0, -9], 9.6, [0, 0, -9], 10.4, Z)},
    "rightLeg": {"rotation": keys(0, Z, 0.8, [-88, 10, 0], 11.0, [-88, 10, 0], 11.8, Z)},
    "leftLeg": {"rotation": keys(0, Z, 0.8, [-84, -8, 0], 11.0, [-84, -8, 0], 11.8, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.8, [-48, -16, 0], 11.0, [-48, -16, 0], 11.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [-40, 24, 0], 11.0, [-40, 24, 0], 11.8, Z)},
    "head": {"rotation": keys(0, Z, 2.0, Z, 2.8, [8, -10, 16], 9.6, [8, -10, 16], 10.4, Z)},
}, override=ALL, pivot=[0, 12, 0], blend=0.2)
romance["sit_together.partner"] = clip(12.0, {
    "root": {"position": sit_pos, "rotation": keys(0, Z, 3.0, Z, 3.6, [0, 0, 4], 9.4, [0, 0, 4], 10.2, Z)},
    "rightLeg": {"rotation": keys(0, Z, 0.8, [-86, 8, 0], 11.0, [-86, 8, 0], 11.8, Z)},
    "leftLeg": {"rotation": keys(0, Z, 0.8, [-90, -10, 0], 11.0, [-90, -10, 0], 11.8, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.8, [-30, 0, 10], 3.0, [-30, 0, 10], 3.8, [-25, 0, 32], 9.4, [-25, 0, 32], 10.2, [-30, 0, 10], 11.0, [-30, 0, 10], 11.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [-50, 18, 0], 11.0, [-50, 18, 0], 11.8, Z)},
    "head": {"rotation": keys(0, Z, 3.0, Z, 3.6, [6, 0, -8], 9.4, [6, 0, -8], 10.2, Z)},
}, override=ALL, pivot=[0, 12, 0], blend=0.2)

# ================================================================ ИГРИВОЕ
# ---------------------------------------------------------------- ДАЙ ПЯТЬ (1.8 с, 0.92)
hf = keys(0, Z, 0.4, [-150, -18, 0], 0.55, ([-136, -18, 0], "out"), 0.7, [-158, -18, 0], 1.1, [-120, -10, 0], 1.6, Z)
playful["high_five"] = clip(1.8, {
    "rightArm": {"rotation": hf},
    "root": {"position": keys(0, Z, 0.5, Z, 0.7, [0, 2.2, 0], 0.95, Z)},
    "head": {"rotation": keys(0, Z, 0.5, [-10, 0, 0], 1.2, [-4, 0, 0], 1.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.6, Z, 0.75, [-20, 0, -30], 1.3, Z)},
}, override=("rightArm",))
playful["high_five.partner"] = clip(1.8, {"rightArm": {"rotation": hf}}, override=("rightArm",))

# ---------------------------------------------------------------- ПОКРУЖИТЬ (3.8 с, 0.8)
playful["twirl"] = clip(3.8, {
    "root": {"rotation": keys(0, Z, 0.6, Z, 1.55, ([0, 360, 0], "inout"), 1.65, [0, 360, 0], 2.55, ([0, 720, 0], "inout"),
                              2.8, [0, 720, 0], 3.1, [14, 720, 0], 3.5, [14, 720, 0], 3.8, [0, 720, 0]),
             "position": keys(0, Z, 0.6, Z, 1.1, [0, 0.8, 0], 1.6, Z, 2.1, [0, 0.8, 0], 2.6, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, [-172, 12, 0], 2.6, [-172, 12, 0], 3.0, [-15, 0, -28], 3.5, [-15, 0, -28], 3.8, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.6, [-20, 0, 30], 2.6, [-20, 0, 30], 3.0, [-15, 0, 28], 3.5, [-15, 0, 28], 3.8, Z)},
    "rightLeg": {"rotation": keys(0, Z, 2.8, Z, 3.1, [22, 0, 0], 3.5, [22, 0, 0], 3.8, Z)},
    "head": {"rotation": keys(0, Z, 0.6, [-12, 0, 0], 2.6, [-12, 0, 0], 3.1, [16, 0, 0], 3.5, [16, 0, 0], 3.8, Z)},
}, override=ARMS_HEAD)
playful["twirl.partner"] = clip(3.8, {
    "rightArm": {"rotation": keys(0, Z, 0.5, [-172, -12, 0], 2.6, [-172, -12, 0], 2.9, Z)},
    "leftArm": {"rotation": {**osc(2.9, 3.6, 0.2, [-80, 30, 0], [-80, 10, 0], start=Z), "3.8": Z}},
    "head": {"rotation": keys(0, Z, 0.6, [-8, 0, 0], 2.6, [-8, 0, 0], 3.0, [4, 0, 0], 3.8, Z)},
}, override=ARMS_HEAD)

# ---------------------------------------------------------------- ШЛЁПНУТЬ (3.2 с) — спутник стоит спиной
playful["slap.partner"] = clip(3.2, {
    "rightArm": {"rotation": keys(0, Z, 0.32, [40, -12, 0], 0.5, ([-42, -26, 0], "in"), 0.75, [-34, -24, 0], 1.3, Z)},
    "root": {"rotation": keys(0, Z, 0.32, [-3, 0, 0], 0.5, [7, 0, 0], 0.9, [4, 0, 0], 1.4, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [14, 0, 0], 1.0, [6, 0, 0], 1.6, Z, 2.0, [-4, 0, -6], 3.2, Z)},
}, override=("rightArm", "head"))
playful["slap"] = clip(3.2, {
    "root": {"position": keys(0, Z, 0.5, Z, 0.66, ([0, 2.6, 0.6], "out"), 0.9, Z, 1.4, Z),
             "rotation": keys(0, Z, 0.5, Z, 0.66, [-8, 0, 0], 0.9, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.5, Z, 0.62, [-160, 0, 30], 0.9, [-150, 0, 25], 1.2, [38, 18, 0], 1.7, [-15, 0, 36],
                                  2.8, [-15, 0, 36], 3.2, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, Z, 0.62, [-160, 0, -30], 0.9, [-150, 0, -25], 1.2, [38, -18, 0], 1.7, [-15, 0, -36],
                                 2.8, [-15, 0, -36], 3.2, Z)},
    "head": {"rotation": keys(0, Z, 0.55, Z, 0.66, [-20, 0, 0], 1.0, [-6, 0, 0], 1.7, [-8, 0, -12], 2.2, [-8, 14, -12],
                              2.5, [-8, -14, -12], 2.8, [-8, 0, -12], 3.2, Z)},
    "rightLeg": {"rotation": keys(0, Z, 0.55, Z, 0.66, [24, 0, 0], 0.9, Z)},
}, override=ARMS_HEAD)

# ---------------------------------------------------------------- ЩЕКОТКА (3.5 с, 0.62)
tick_r = {"0": Z, "0.4": [-72, -14, 0], **osc(0.5, 2.7, 0.14, [-72, -22, 0], [-72, -8, 0]), "2.9": [-72, -14, 0], "3.3": Z}
tick_l = {"0": Z, "0.4": [-72, 14, 0], **osc(0.5, 2.7, 0.14, [-72, 8, 0], [-72, 22, 0]), "2.9": [-72, 14, 0], "3.3": Z}
playful["tickle.partner"] = clip(3.5, {
    "rightArm": {"rotation": tick_r}, "leftArm": {"rotation": tick_l},
    "root": {"rotation": keys(0, Z, 0.4, [6, 0, 0], 2.7, [6, 0, 0], 2.9, [-6, 0, 0], 3.3, Z),
             "position": keys(0, Z, 2.7, Z, 2.95, [0, 0, -1.6], 3.4, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [12, 0, 0], 2.7, [12, 0, 0], 3.2, Z)},
}, override=ARMS_HEAD)
playful["tickle"] = clip(3.5, {
    "root": {"rotation": {"0": Z, **osc(0.45, 2.6, 0.16, [-5, 0, 6], [-5, 0, -6]), "2.75": [4, 0, 0], "3.3": Z},
             "position": {"0": Z, **osc(0.45, 2.6, 0.32, [0, -0.6, 0], [0, 0.4, 0]), "2.8": Z}},
    "rightArm": {"rotation": keys(0, Z, 0.45, [-25, -10, -10], 2.6, [-25, -10, -10], 2.8, [-80, -10, 0], 3.1, [-60, 0, 0], 3.4, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.45, [-25, 10, 10], 2.6, [-25, 10, 10], 2.8, [-80, 10, 0], 3.1, [-60, 0, 0], 3.4, Z)},
    "head": {"rotation": {"0": Z, **osc(0.45, 2.6, 0.2, [-22, 8, 8], [-18, -8, -8]), "2.8": [-4, 0, 0], "3.4": Z}},
}, override=ARMS_HEAD)

# ---------------------------------------------------------------- ЩЁЛКНУТЬ ПО НОСУ (2.2 с, 0.82)
playful["boop.partner"] = clip(2.2, {
    "rightArm": {"rotation": keys(0, Z, 0.4, [-108, -20, 0], 0.55, ([-116, -18, 0], "out"), 0.7, [-108, -20, 0], 1.2, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [6, 0, 0], 1.2, [2, 0, -6], 2.2, Z)},
}, override=("rightArm", "head"))
playful["boop"] = clip(2.2, {
    "head": {"rotation": keys(0, Z, 0.5, Z, 0.62, ([-14, 0, 0], "out"), 0.95, [14, 0, 10], 1.4, [10, 0, 10], 1.7, [0, 0, -6], 2.2, Z),
             "position": keys(0, Z, 0.5, Z, 0.62, [0, 0, -1], 1.0, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.7, Z, 0.95, [-150, -50, 0], 1.5, [-148, -48, 0], 1.9, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.7, Z, 0.95, [-150, 50, 0], 1.5, [-148, 48, 0], 1.9, Z)},
    "root": {"position": keys(0, Z, 0.5, Z, 0.62, [0, 0, -0.8], 1.0, Z, 1.6, [0, 0.9, 0], 1.8, Z)},
}, override=ARMS_HEAD)

# ================================================================ СОЛО
solo["wave"] = clip(2.0, {
    "rightArm": {"rotation": {"0": Z, "0.3": [-170, 0, 18], **osc(0.35, 1.6, 0.3, [-170, 0, 40], [-170, 0, 6]), "1.9": Z}},
    "head": {"rotation": keys(0, Z, 0.3, [-6, 0, 8], 1.6, [-6, 0, 8], 2.0, Z)},
    "root": {"rotation": keys(0, Z, 0.3, [0, 0, -3], 1.6, [0, 0, -3], 2.0, Z)},
}, override=("rightArm",))

dance_r = {}
dance_l = {}
for i in range(9):
    t = 0.3 + i * 0.6
    dance_r[fmt(t)] = [-160, 0, 30] if i % 2 == 0 else [-40, 0, 40]
    dance_l[fmt(t)] = [-40, 0, -40] if i % 2 == 0 else [-160, 0, -30]
dance_r["0"] = Z; dance_l["0"] = Z; dance_r["5.5"] = Z; dance_l["5.5"] = Z
solo["dance"] = clip(5.5, {
    "rightArm": {"rotation": dict(sorted(dance_r.items(), key=lambda kv: float(kv[0])))},
    "leftArm": {"rotation": dict(sorted(dance_l.items(), key=lambda kv: float(kv[0])))},
    "root": {"rotation": {"0": Z, **osc(0.3, 3.3, 0.6, [0, 0, 7], [0, 0, -7]), "3.6": [0, 0, 0],
                          "4.5": {"value": [0, 360, 0], "ease": "inout"}, "5.5": [0, 360, 0]},
             "position": {"0": Z, **osc(0.3, 3.3, 0.6, [1.2, 0.6, 0], [-1.2, 0, 0]), "3.6": Z, "4.0": [0, 1.4, 0], "4.5": Z}},
    "head": {"rotation": {"0": Z, **osc(0.3, 3.3, 0.6, [-6, 0, -9], [-6, 0, 9]), "3.6": Z}},
    "rightLeg": {"rotation": {"0": Z, **osc(0.3, 3.3, 0.6, [-18, 0, 4], [4, 0, 0]), "3.6": Z}},
    "leftLeg": {"rotation": {"0": Z, **osc(0.3, 3.3, 0.6, [4, 0, 0], [-18, 0, -4]), "3.6": Z}},
}, override=ARMS_HEAD)

solo["shy"] = clip(2.5, {
    "rightArm": {"rotation": keys(0, Z, 0.4, [-28, -40, 0], 2.1, [-28, -40, 0], 2.5, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.4, [-28, 40, 0], 2.1, [-28, 40, 0], 2.5, Z)},
    "head": {"rotation": {"0": Z, "0.4": [28, 0, 0], **osc(0.6, 2.0, 0.45, [28, 10, 6], [28, -6, -4]), "2.5": Z}},
    "rightLeg": {"rotation": {"0": Z, **osc(0.4, 2.0, 0.5, [0, 18, 0], [0, -4, 0]), "2.5": Z}},
    "root": {"rotation": keys(0, Z, 0.4, [4, 0, 0], 2.1, [4, 0, 0], 2.5, Z)},
}, override=ARMS_HEAD)

solo["cheer"] = clip(1.8, {
    "rightArm": {"rotation": keys(0, Z, 0.25, [-175, 0, 30], 0.6, [-170, 0, 40], 0.9, [-175, 0, 28], 1.4, [-175, 0, 34], 1.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.25, [-175, 0, -30], 0.6, [-170, 0, -40], 0.9, [-175, 0, -28], 1.4, [-175, 0, -34], 1.8, Z)},
    "root": {"position": keys(0, Z, 0.25, [0, -0.8, 0], 0.5, ([0, 3, 0], "out"), 0.75, Z, 1.0, [0, 1.6, 0], 1.2, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [-18, 0, 0], 1.4, [-12, 0, 0], 1.8, Z)},
}, override=ARMS_HEAD)

solo["stretch"] = clip(2.8, {
    "rightArm": {"rotation": keys(0, Z, 0.8, [-178, 0, 12], 1.8, [-180, 0, 4], 2.3, [-90, 0, 50], 2.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [-178, 0, -12], 1.8, [-180, 0, -4], 2.3, [-90, 0, -50], 2.8, Z)},
    "root": {"rotation": keys(0, Z, 0.8, [-6, 0, 0], 1.3, [-6, 0, 6], 1.8, [-6, 0, -6], 2.3, Z),
             "position": keys(0, Z, 0.8, [0, 0.8, 0], 1.8, [0, 0.8, 0], 2.3, Z)},
    "head": {"rotation": keys(0, Z, 0.8, [-30, 0, 0], 1.8, [-28, 0, 4], 2.4, [6, 0, 0], 2.8, Z)},
}, override=ARMS_HEAD)

solo["sky"] = clip(4.0, {
    "head": {"rotation": keys(0, Z, 0.6, [-55, 0, 0], 2.0, [-55, -25, 0], 3.2, [-55, 20, 0], 3.7, [-30, 0, 0], 4.0, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.8, [-158, -14, 0], 2.0, [-158, -30, 0], 3.2, [-158, 8, 0], 3.7, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.8, [12, 0, -10], 3.4, [12, 0, -10], 3.8, Z)},
    "root": {"rotation": keys(0, Z, 0.8, [-4, 0, 0], 3.4, [-4, 0, 0], 3.8, Z)},
}, override=ARMS_HEAD)

solo["gift"] = clip(1.8, {
    "rightArm": {"rotation": keys(0, Z, 0.4, [-70, -18, 0], 1.3, [-70, -18, 0], 1.7, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.4, [-70, 18, 0], 1.3, [-70, 18, 0], 1.7, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [18, 0, 6], 1.3, [10, 0, 6], 1.8, Z)},
    "root": {"rotation": keys(0, Z, 0.4, [10, 0, 0], 1.2, [6, 0, 0], 1.8, Z)},
}, override=ARMS_HEAD)

solo["think"] = clip(4.0, {
    "rightArm": {"rotation": keys(0, [-112, -48, 0], 2.0, [-118, -50, 0], 4.0, [-112, -48, 0])},
    "leftArm": {"rotation": keys(0, [-38, 42, 0], 4.0, [-38, 42, 0])},
    "head": {"rotation": keys(0, [8, 0, 10], 1.3, [6, 12, 12], 2.6, [10, -8, 8], 4.0, [8, 0, 10])},
}, loop=True, override=ARMS_HEAD, blend=0.35)

solo["laugh"] = clip(2.2, {
    "head": {"rotation": {"0": Z, **osc(0.2, 1.8, 0.2, [-24, 0, 4], [-16, 0, -4]), "2.2": Z}},
    "root": {"rotation": {"0": Z, **osc(0.2, 1.8, 0.2, [-5, 0, 3], [-2, 0, -3]), "2.2": Z},
             "position": {"0": Z, **osc(0.2, 1.8, 0.2, [0, 0.5, 0], [0, -0.3, 0]), "2.2": Z}},
    "rightArm": {"rotation": keys(0, Z, 0.3, [-40, -36, 0], 1.8, [-40, -36, 0], 2.2, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.3, [-40, 36, 0], 1.8, [-40, 36, 0], 2.2, Z)},
}, override=ARMS_HEAD)

solo["bow"] = clip(1.8, {
    "root": {"rotation": keys(0, Z, 0.5, [22, 0, 0], 1.1, [22, 0, 0], 1.6, Z)},
    "rightLeg": {"rotation": keys(0, Z, 0.5, [20, 18, 0], 1.1, [20, 18, 0], 1.6, Z)},
    "rightArm": {"rotation": keys(0, Z, 0.5, [-10, 0, 32], 1.1, [-10, 0, 32], 1.6, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, [-10, 0, -32], 1.1, [-10, 0, -32], 1.6, Z)},
    "head": {"rotation": keys(0, Z, 0.5, [20, 0, 0], 1.1, [20, 0, 0], 1.6, Z)},
}, override=ARMS_HEAD)

solo["point"] = clip(2.5, {
    "rightArm": {"rotation": keys(0, Z, 0.4, [-95, -6, 0], 2.0, [-95, -6, 0], 2.5, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [0, 0, 0], 1.2, [0, -40, 0], 1.8, [0, -40, 0], 2.2, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.4, [10, 0, -8], 2.0, [10, 0, -8], 2.5, Z)},
}, override=("rightArm",))

# ================================================================ В ПОКОЕ (сами по себе, только на клиенте)
idle["idle_hair"] = clip(2.4, {
    "rightArm": {"rotation": keys(0, Z, 0.5, [-158, -42, 0], 1.0, [-162, -46, 0], 1.5, [-158, -42, 0], 2.1, Z)},
    "head": {"rotation": keys(0, Z, 0.5, [-4, 0, 12], 1.6, [-4, 0, 12], 2.2, Z)},
}, override=("rightArm",), blend=0.4)
idle["idle_look"] = clip(3.6, {
    "head": {"rotation": keys(0, Z, 0.8, [0, -45, 0], 1.6, [0, -45, 0], 2.4, [0, 40, 0], 3.0, [0, 40, 0], 3.6, Z)},
}, blend=0.4)
idle["idle_armscross"] = clip(5.0, {
    "rightArm": {"rotation": keys(0, Z, 0.5, [-62, -52, 0], 4.5, [-62, -52, 0], 5.0, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.55, [-56, 50, 0], 4.5, [-56, 50, 0], 5.0, Z)},
    "head": {"rotation": keys(0, Z, 0.6, [-4, 0, 0], 2.5, [-4, 12, 0], 4.4, [-4, 0, 0], 5.0, Z)},
    "root": {"rotation": keys(0, Z, 0.6, [0, 0, 2], 4.4, [0, 0, 2], 5.0, Z)},
}, override=ARMS_HEAD, blend=0.4)
idle["idle_behind"] = clip(4.4, {
    "rightArm": {"rotation": keys(0, Z, 0.5, [24, 22, 0], 3.9, [24, 22, 0], 4.4, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.5, [24, -22, 0], 3.9, [24, -22, 0], 4.4, Z)},
    "root": {"rotation": {"0": Z, **osc(0.5, 3.9, 1.1, [0, 0, 3], [0, 0, -3]), "4.4": Z}},
    "head": {"rotation": {"0": Z, **osc(0.5, 3.9, 1.1, [-4, 0, -5], [-4, 0, 5]), "4.4": Z}},
}, override=ARMS_HEAD, blend=0.4)
idle["idle_neck"] = clip(2.6, {
    "head": {"rotation": keys(0, Z, 0.6, [0, 0, 22], 1.2, [6, 0, 0], 1.8, [0, 0, -22], 2.6, Z)},
}, blend=0.3)
idle["idle_tap"] = clip(2.0, {
    "rightLeg": {"rotation": {"0": Z, **osc(0.3, 1.7, 0.35, [-14, 0, 0], [0, 0, 0]), "2.0": Z}},
    "head": {"rotation": keys(0, Z, 0.4, [10, 0, 0], 1.6, [10, 0, 0], 2.0, Z)},
}, blend=0.3)
idle["talk_a"] = clip(1.8, {
    "rightArm": {"rotation": keys(0, Z, 0.35, [-48, -20, 0], 0.8, [-58, -8, 10], 1.3, [-44, -22, 0], 1.8, Z)},
    "head": {"rotation": keys(0, Z, 0.4, [-4, 0, 5], 1.2, [2, 0, -3], 1.8, Z)},
}, blend=0.3)
idle["talk_b"] = clip(1.8, {
    "rightArm": {"rotation": keys(0, Z, 0.4, [-38, -10, 14], 1.3, [-40, -8, 16], 1.8, Z)},
    "leftArm": {"rotation": keys(0, Z, 0.4, [-38, 10, -14], 1.3, [-40, 8, -16], 1.8, Z)},
    "head": {"rotation": keys(0, Z, 0.5, [0, 8, 0], 1.3, [0, -6, 0], 1.8, Z)},
}, blend=0.3)


def write(name, data):
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
        json.dump({"format": "heartbound-clips-1", "animations": data}, f, ensure_ascii=False, indent=1)
    print(name, len(data), "клипов")


write("romance.json", romance)
write("playful.json", playful)
write("solo.json", solo)
write("idle.json", idle)
