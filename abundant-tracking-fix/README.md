# 어반던트 홈페이지: 방문·상담 측정 복구

화면, 문구, 예약 시스템은 바꾸지 않습니다. 두 번에 나눠 올려 주세요.

| 단계 | 지금 기록되지 않는 것 | 올릴 것 | 서버 수정 |
|---|---|---|---|
| 1차 | 한국어 홈의 비용표를 본 사람 | `step1/` 파일 2개 | 필요 없을 것으로 봅니다. 시험 접수로 확인해 주세요. |
| 2차 | 틱톡·X·샤오홍슈 유입, LINE·WhatsApp·WeChat 클릭, 옆라인 상담 버튼 | `step2/` 파일 4개와 옆라인 페이지 한 줄 | **파일보다 먼저** 해야 합니다. |

## 올리기 전

파일 이름과 위치는 지금과 같습니다(예: `https://abundantsmp.com/price-metrics.js`).

2026년 12월 29일 오후 1시(한국 시각)에 공개된 파일로 만들었습니다. 원본의 크기나 해시가 아래와 다르면 그사이 바뀐 것이니, 통째로 덮지 말고 `changes.diff`의 줄만 옮겨 주세요.

| 파일 | 원본 크기(바이트) | 원본 SHA-256 앞 12자리 | 수정본 크기 |
|---|---|---|---|
| `price-metrics.js` | 4053 | `30c5291c9abf` | 4191 |
| `journey-metrics.js` | 5649 | `26fac8e63d89` | 5639 |
| `ab-geo.js` | 11417 | `0b76d06eec1b` | 12182 |
| `visitor-nav.js` | 13030 | `38348d713130` | 13376 |
| `form-progress.js` | 8827 | `fdf75eca996f` | 8848 |
| `cta-metrics.js` | 4415 | `16f0f5f4a273` | 4519 |

## 1차: 비용표 측정

**원인:** `price-metrics.js`와 `journey-metrics.js`는 `#cost-compare .ab-price-guide`를 찾습니다. 지금 한국어 홈의 표에는 이 클래스가 없어 `/api/price-measure`로 아무것도 보내지 않습니다. 두 파일이 지금 있는 `#cost-compare table`을 찾도록 바꿨습니다.

이 측정을 일부러 끈 것이라면 1차는 올리지 말고 알려 주세요.

1. `step1/`의 두 파일을 올립니다.
2. 크롬 시크릿 창에서 한국어 홈을 열고, 개발자 도구의 네트워크 탭을 `price-measure`로 거릅니다.

   | 행동 | 나와야 하는 `kind` |
   |---|---|
   | 홈 열기 | `home` |
   | 비용표를 1초 이상 보기 | `view` |
   | 이어서 상담 신청 버튼 누르기 | `click` |

3. 응답이 200번대인지 봅니다. 400번대나 500번대면 서버가 이 측정을 더는 받지 않는 것이니 원래 파일로 되돌려 주세요.
4. 이어서 시험 접수를 한 건 보내 접수번호가 나오는지 확인합니다. 신청서에 `priceMeasurementKey`가 다시 실리기 때문입니다.

## 2차: 유입 경로와 버튼

### ① 서버를 먼저 고칩니다

> **순서를 바꾸지 마세요.** `/api/booking`이 모르는 값을 거절하게 되어 있다면, 파일을 먼저 올린 순간부터 틱톡·X·샤오홍슈로 온 손님의 **상담 신청이 실패합니다.** 서버 코드는 보지 못해 실제로 거절하는지는 모릅니다.

| 주소 | 항목 | 새로 받아야 할 값 |
|---|---|---|
| `/api/booking` | `entry`, `geoChannel` | `tiktok`, `x`, `xiaohongshu` |
| `/api/geo`, `/api/form-progress`, `/api/consultation-click`, `/api/cta-measure`, `/api/price-measure` | `channel` | `tiktok`, `x`, `xiaohongshu` |
| `/api/geo` | `kind` | `line`, `whatsapp`, `wechat` |
| `/api/cta-measure` | `button` | `temple_bottom` |

- DB에 값 제한이 걸려 있으면 함께 늘려 주세요. `x`는 한 글자입니다.
- 통계 화면에도 새 이름(틱톡, X, 샤오홍슈, LINE, WhatsApp, WeChat, 옆라인 버튼)이 보여야 합니다.

### ② 파일을 올립니다

1. `step2/`의 네 파일을 올립니다. 다른 작업에서 이 파일에 추가한 줄이 있다면 지우지 말고 합쳐 주세요.
2. `/cases/temple/` 페이지에서 한 줄을 바꿉니다. 이 줄은 페이지에 한 번만 나옵니다.

찾기:

```html
<script src="/journey-metrics.js" defer></script>
```

바꾸기:

```html
<script src="/journey-metrics.js" defer></script><script src="/cta-metrics.js" defer></script>
```

### ③ 확인합니다

유입 경로는 매번 시크릿 창을 새로 열어 확인해 주세요. 같은 탭에는 이전 유입이 남습니다.

| 행동 | 요청 | 나와야 하는 값 |
|---|---|---|
| `/?utm_source=tiktok&utm_medium=social` 열기 | `/api/geo` | `kind`: `visit`, `channel`: `tiktok` |
| `utm_source`를 `x`, `xiaohongshu`로 바꿔 열기 | `/api/geo` | `channel`: `x`, `xiaohongshu` |
| 위 주소마다 들어와 시험 접수 보내기 | `/api/booking` | `entry`와 `geoChannel`이 그 값으로 같고, 접수번호가 나옴 |
| 일본어 페이지 하단의 LINE 누르기 | `/api/geo` | `kind`: `line` |
| 영어 페이지 하단의 WhatsApp 누르기 | `/api/geo` | `kind`: `whatsapp` |
| 중국어 간체 페이지 하단의 微信 누르기 | `/api/geo` | `kind`: `wechat` |
| 옆라인 사진 아래의 상담 버튼을 보고 누르기 | `/api/cta-measure` | `impression` 다음 `click`, `button`: `temple_bottom` |

- `cta-metrics.js`는 `abundantsmp.com`에서만 작동합니다. 시험용 주소에서는 기록이 나오지 않습니다.
- 추적 거부(GPC, Do Not Track)를 켠 브라우저와 자동화 브라우저에서는 측정 전체가 꺼집니다.

## 되돌리기

- **1차:** 원래 파일 두 개로 되돌립니다.
- **2차:** 파일을 먼저 되돌리고, 서버는 그다음에 되돌립니다.

## 숫자를 읽을 때

- 1차와 2차를 올린 날짜를 적어 두세요. 그 전의 0은 "없었음"이 아니라 "기록되지 않음"입니다.
- 1차 뒤에는 홈 구역 기록에서 상담 안내(4번)가 줄고 비용(5번)이 생깁니다. 비용표가 상담 안내 안에 있어 지금까지 4번으로 세었습니다.
- 2차 뒤에는 '기타 유입'이 줄어듭니다. 중국어 간체의 신청서 클릭도 줄어드는데, 하단 微信 버튼을 신청서 클릭으로 세고 있었기 때문입니다.

## 이번에 바꾸지 않은 것

- **외국어 홈 6쪽의 비용 측정:** 비용표 없이 문단만 있어 측정하지 않습니다. 한국어 홈처럼 `<div id="cost-compare">` 안에 표를 넣으면 자동으로 기록됩니다.
- **스레드와 카카오:** `ab-geo.js`는 구분하지만 `visitor-nav.js`가 신청서에 싣는 `entry`에서는 구분하지 않습니다.

## 시험 결과

공개된 페이지의 사본에서 크롬으로 시험했습니다. 실제 서버에는 아무것도 보내지 않았습니다.

| 시험 | 결과 |
|---|---|
| 한국어 홈 비용표(휴대폰, PC) | 수정 전 0건. 수정 후 `home`, `view`, `click`이 기록되고 신청서와 연결됨 |
| 비용표를 0.35초 만에 지나침 | `view` 없음(정상) |
| 기존 유입 42가지 | 모두 그대로 |
| 새 유입 15가지 | 모두 구분됨 |
| LINE·WhatsApp·WeChat 버튼(7개 언어) | 모두 기록됨. 전화·카카오톡·신청서 버튼은 그대로 |
| 98쪽 전체 | 한국어 홈과 옆라인만 달라짐. 화면 오류 없음 |
| 측정 서버가 거절하거나 멈춘 경우 | 상담 신청은 정상으로 접수됨 |
| 추적 거부 설정 | 아무것도 보내지 않음 |

**확인하지 못한 것:** 실제 서버가 새 값을 받는지, 실제 아이폰 사파리와 앱 안 브라우저에서의 동작.
