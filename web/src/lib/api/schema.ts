/**
 * Generated from contract/openapi.json by `npm run api:types`. Do not edit by hand.
 * Import the named types from "@/lib/api/types" rather than from this file.
 */

export type paths = {
    "/api/v1/admin/actions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["adminActions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/admin/overview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["adminOverview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/admin/system": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["adminSystem"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/admin/users": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["adminUsers"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/admin/users/{userId}/restore": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["adminRestore"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/admin/users/{userId}/suspend": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["adminSuspend"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/auth/logout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["authLogout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/auth/otp/request": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["authRequestCode"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/auth/otp/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["authVerifyCode"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/auth/refresh": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["authRefresh"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/demo": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["demoInfo"];
        put?: never;
        post: operations["demoStart"];
        delete: operations["demoEnd"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/demo/switch": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["demoSwitchSides"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/invites/{token}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["invitePreview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/invites/{token}/accept": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inviteAccept"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["meMe"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["meUpdate"];
        trace?: never;
    };
    "/api/v1/me/delete": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["privacyDeletionPreview"];
        put?: never;
        post: operations["privacyDelete"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me/delete/request": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["privacyRequestDeletion"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me/export": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["privacyDownload"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me/notification-preferences": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["notificationPreferences"];
        put: operations["notificationUpdate"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/me/terms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["meAcceptTerms"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/meta": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["metaMeta"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/notifications": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["notificationList"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/notifications/{id}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["notificationRead"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/notifications/read-all": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["notificationReadAll"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/notifications/unread-count": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["notificationUnread"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/payments/simulator/{orderId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["simulatorPay"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/photos/{photoId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["photoPhoto"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["tenancyList"];
        put?: never;
        post: operations["tenancyCreate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["tenancyGet"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{id}/activity": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["tenancyActivity"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{id}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["tenancyCancel"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{id}/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["tenancyConfirm"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{id}/property": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["tenancyUpdateProperty"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{id}/terms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["tenancyUpdateTerms"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/agreement": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["agreementView"];
        put?: never;
        post: operations["agreementUpload"];
        delete: operations["agreementDelete"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/agreement/analysis": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["agreementAnalyze"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/agreement/file": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["agreementFile"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/agreement/questions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["agreementAsk"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/agreement/text": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["agreementPaste"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["inspectionList"];
        put?: never;
        post: operations["inspectionStart"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["inspectionGet"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/amendments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionAmend"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/complete": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionComplete"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/finalize": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionFinalizeReview"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/items": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionAddItem"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/items/{itemId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["inspectionUpdateItem"];
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/items/{itemId}/photos": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionUploadPhoto"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/items/{itemId}/photos/{photoId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["inspectionDeletePhoto"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/items/{itemId}/review": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["inspectionReview"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/reopen": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionReopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/report.pdf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["inspectionReport"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/review/accept-remaining": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionAcceptRemaining"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/sign": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inspectionSign"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/inspections/{inspectionId}/verify": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["inspectionVerify"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/invites": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["inviteCreate"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/invites/{inviteId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["inviteRevoke"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/move-out": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["moveOutOverview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/notice": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["moveOutGiveNotice"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/notice/withdraw": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["moveOutWithdraw"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["rentOverview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/orders": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rentCreateOrder"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/payments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rentRecordOffline"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/payments/{paymentId}/checkout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rentCompleteCheckout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/payments/{paymentId}/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rentConfirm"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/payments/{paymentId}/receipt.pdf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["rentReceipt"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/payments/{paymentId}/reject": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rentReject"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rent/payments/{paymentId}/void": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["rentVoidPayment"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["repairList"];
        put?: never;
        post: operations["repairRaise"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["repairGet"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/acknowledge": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairAcknowledge"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/cancel": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairCancel"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/close": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairClose"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairComment"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/photos": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairPhoto"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/reopen": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairReopen"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/resolve": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairResolve"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/repairs/{ticketId}/start": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["repairStart"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rooms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["roomAddRoom"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rooms/{roomId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["roomDeleteRoom"];
        options?: never;
        head?: never;
        patch: operations["roomRenameRoom"];
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rooms/{roomId}/items": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["roomAddItem"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/rooms/{roomId}/items/{itemId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["roomUpdateItem"];
        post?: never;
        delete: operations["roomDeleteItem"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["settlementView"];
        put?: never;
        post: operations["settlementStart"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/claims": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementAddClaim"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/claims/{claimId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["settlementEditClaim"];
        post?: never;
        delete: operations["settlementDeleteClaim"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/claims/{claimId}/respond": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementRespond"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/claims/{claimId}/revise": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementRevise"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/claims/{claimId}/withdraw": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementWithdraw"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/finalize": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementFinalizeAfterDeadline"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/propose": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementPropose"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/refund": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementRecordRefund"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/refund/confirm": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementConfirmRefund"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/refund/not-received": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["settlementRefundNotReceived"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/tenancies/{tenancyId}/settlement/statement.pdf": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["settlementStatement"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/verify/{code}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["verifyVerify"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/v1/webhooks/razorpay": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["gatewayWebhookRazorpay"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
};
export type webhooks = Record<string, never>;
export type components = {
    schemas: {
        AccountDeletionPreview: {
            allowed: boolean;
            blocking: components["schemas"]["AccountDeletionTenancyRef"][];
            draftsToCancel: components["schemas"]["AccountDeletionTenancyRef"][];
        };
        AccountDeletionTenancyRef: {
            property: string;
            status: string;
            /** Format: uuid */
            tenancyId: string;
        };
        AdminActionRow: {
            action: string;
            admin: string;
            /** Format: date-time */
            createdAt: string;
            detail: string;
            /** Format: uuid */
            id: string;
            target: string;
        };
        AdminAgreements: {
            /** Format: int64 */
            aiExplanations: number;
            /** Format: int64 */
            aiTokensLast30Days: number;
            /** Format: int64 */
            documents: number;
            /** Format: int64 */
            explanations: number;
            /** Format: int64 */
            questions: number;
        };
        AdminComponent: {
            detail: string;
            /** Format: int64 */
            latencyMillis: number;
            up: boolean;
        };
        AdminDailyCount: {
            /** Format: int64 */
            count: number;
            /** Format: date */
            day: string;
        };
        AdminOutbox: {
            /** Format: int64 */
            dead: number;
            /** Format: date-time */
            oldestPendingSince: string | null;
            /** Format: int64 */
            pending: number;
            /** Format: int64 */
            sentLast24Hours: number;
        };
        AdminOverview: {
            agreements: components["schemas"]["AdminAgreements"];
            inspectionsByStatus: {
                [key: string]: number;
            };
            payments: components["schemas"]["AdminPayments"];
            repairsByStatus: {
                [key: string]: number;
            };
            settlementsByStatus: {
                [key: string]: number;
            };
            signups: components["schemas"]["AdminDailyCount"][];
            tenanciesByStatus: {
                [key: string]: number;
            };
            users: components["schemas"]["AdminUsers"];
        };
        AdminPayments: {
            /** Format: int64 */
            awaitingConfirmation: number;
            /** Format: int64 */
            openOrders: number;
            /** Format: int64 */
            settledLast30Days: number;
            /** Format: int64 */
            settledPaiseLast30Days: number;
            /** Format: int64 */
            webhookEventsLast30Days: number;
        };
        AdminSuspendRequest: {
            reason: string;
        };
        AdminSystemStatus: {
            ai: string;
            database: components["schemas"]["AdminComponent"];
            environment: string;
            jobsEnabled: boolean;
            metricsEnabled: boolean;
            outbox: components["schemas"]["AdminOutbox"];
            payments: string;
            redis: components["schemas"]["AdminComponent"];
            schemaVersion: string;
            /** Format: date-time */
            startedAt: string;
            storage: string;
            version: string;
        };
        AdminUserPage: {
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            total: number;
            users: components["schemas"]["AdminUserRow"][];
        };
        AdminUserRow: {
            admin: boolean;
            /** Format: date-time */
            createdAt: string;
            displayName: string | null;
            email: string;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            lastLoginAt: string | null;
            /** Format: date-time */
            suspendedAt: string | null;
            suspendedReason: string | null;
            /** Format: int64 */
            tenancies: number;
        };
        AdminUsers: {
            /** Format: int64 */
            activeLast30Days: number;
            /** Format: int64 */
            newLast30Days: number;
            /** Format: int64 */
            suspended: number;
            /** Format: int64 */
            total: number;
        };
        AgreementActions: {
            analyze: boolean;
            ask: boolean;
            delete: boolean;
            upload: boolean;
        };
        AgreementAiInfo: {
            enabled: boolean;
            providerName: string | null;
        };
        AgreementAnalysisView: {
            /** Format: date-time */
            createdAt: string;
            /** @enum {string} */
            engine: "rules" | "ai";
            /** Format: uuid */
            id: string;
            /** Format: int32 */
            itemCount: number;
            model: string | null;
            notes: string[];
            requestedBy: string;
            summary: components["schemas"]["AnalysisPoint"][];
            terms: components["schemas"]["AgreementTermView"][];
            /** Format: int32 */
            verifiedCount: number;
            watchOuts: components["schemas"]["AnalysisWatchOut"][];
        };
        AgreementClauseView: {
            label: string;
            /** Format: int32 */
            number: number;
            /** Format: int32 */
            page: number;
            text: string;
        };
        AgreementComparison: {
            agreement: string | null;
            citations: number[];
            key: components["schemas"]["TermKey"];
            label: string;
            rentora: string;
            /** @enum {string} */
            status: "MATCH" | "DIFFERS" | "NOT_IN_RENTORA";
            verified: boolean;
        };
        AgreementDocumentView: {
            fileName: string;
            hasFile: boolean;
            /** Format: uuid */
            id: string;
            /** Format: int32 */
            pageCount: number;
            /** @enum {string} */
            source: "PDF" | "TEXT";
            /** Format: date-time */
            uploadedAt: string;
            uploadedBy: string;
            uploadedByMe: boolean;
        };
        AgreementQuestionRequest: {
            question: string;
        };
        AgreementQuestionView: {
            answer: string;
            answered: boolean;
            /** Format: date-time */
            askedAt: string;
            citations: number[];
            /** @enum {string} */
            engine: "rules" | "ai";
            evidence: string | null;
            /** Format: uuid */
            id: string;
            question: string;
            relevant: number[];
            verified: boolean;
        };
        AgreementTermView: {
            /** Format: int64 */
            amount: number | null;
            citations: number[];
            /** Format: date */
            date: string | null;
            evidence: string | null;
            key: components["schemas"]["TermKey"];
            label: string;
            summary: string;
            unit: components["schemas"]["TermKeyUnit"];
            value: string | null;
            verified: boolean;
        };
        AgreementTextRequest: {
            text: string;
            title?: string | null;
        };
        AgreementView: {
            actions: components["schemas"]["AgreementActions"];
            ai: components["schemas"]["AgreementAiInfo"];
            analysis: components["schemas"]["AgreementAnalysisView"] | null;
            clauses: components["schemas"]["AgreementClauseView"][];
            comparison: components["schemas"]["AgreementComparison"][];
            document: components["schemas"]["AgreementDocumentView"] | null;
            questions: components["schemas"]["AgreementQuestionView"][];
        };
        AnalysisPoint: {
            citations: number[];
            evidence: string | null;
            text: string;
            verified: boolean;
        };
        /** @enum {string} */
        AnalysisSeverity: "INFO" | "CAUTION" | "WARNING";
        AnalysisWatchOut: {
            citations: number[];
            code: components["schemas"]["WatchOutCode"];
            evidence: string | null;
            explanation: string;
            severity: components["schemas"]["AnalysisSeverity"];
            title: string;
            verified: boolean;
        };
        AuthCodeRequest: {
            /** Format: email */
            email: string;
        };
        AuthCodeRequestedResponse: {
            /** Format: int64 */
            expiresInSeconds: number;
        };
        AuthSessionResponse: {
            accessToken: string;
            /** Format: int64 */
            expiresInSeconds: number;
            isNewUser: boolean;
            tokenType: string;
            user: components["schemas"]["UserResponse"];
        };
        AuthVerifyRequest: {
            code: string;
            /** Format: email */
            email: string;
        };
        /** @enum {string} */
        Category: "ACCOUNT" | "RENT" | "INSPECTION" | "REPAIRS" | "MOVE_OUT" | "SETTLEMENT";
        /** @enum {string} */
        ChargeKind: "DEPOSIT" | "RENT" | "RENT_ADJUSTMENT" | "DEDUCTION";
        /** @enum {string} */
        ClaimKind: "DAMAGE" | "MISSING_ITEM" | "CLEANING" | "REPAIR" | "UTILITIES" | "OTHER";
        /** @enum {string} */
        ClaimStatus: "PENDING" | "ACCEPTED" | "DEEMED_ACCEPTED" | "DISPUTED" | "WITHDRAWN";
        /** @enum {string} */
        CostBorneBy: "LANDLORD" | "TENANT" | "SHARED";
        DemoInfo: {
            enabled: boolean;
            /** Format: int64 */
            lifetimeMinutes: number;
        };
        /** @enum {string} */
        DemoRole: "TENANT" | "LANDLORD";
        DemoStartRequest: {
            role: components["schemas"]["DemoRole"];
        };
        /** @enum {string} */
        EntryKind: "RENT_CHARGE" | "RENT_ADJUSTMENT" | "DEPOSIT_CHARGE" | "ONLINE_PAYMENT" | "OFFLINE_PAYMENT" | "PAYMENT_VOID" | "DEDUCTION_CHARGE" | "DEPOSIT_APPLIED" | "DEPOSIT_REFUND" | "REFUND_REVERSAL";
        /** @enum {string} */
        GatewayMode: "RAZORPAY" | "SIMULATED" | "DISABLED";
        InspectionAddItemRequest: {
            category: components["schemas"]["ItemCategory"];
            name: string;
            roomName: string;
        };
        InspectionAmendmentView: {
            authorName: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            /** Format: uuid */
            itemId: string | null;
            itemName: string | null;
            text: string;
        };
        InspectionAmendRequest: {
            /** Format: uuid */
            itemId?: string | null;
            text: string;
        };
        InspectionBaselineView: {
            change: components["schemas"]["ItemChange"];
            condition: components["schemas"]["ItemCondition"] | null;
            note: string | null;
            photos: components["schemas"]["InspectionPhotoView"][];
        };
        InspectionComparisonSummary: {
            /** Format: int32 */
            added: number;
            /** Format: int32 */
            better: number;
            /** Format: int32 */
            changed: number;
            /** Format: int32 */
            pending: number;
            /** Format: int32 */
            same: number;
            /** Format: int32 */
            worse: number;
        };
        InspectionDetail: {
            amendments: components["schemas"]["InspectionAmendmentView"][];
            comparison: components["schemas"]["InspectionComparisonSummary"] | null;
            editable: boolean;
            review: components["schemas"]["InspectionReviewState"];
            rooms: components["schemas"]["InspectionRoomGroup"][];
            signoffs: components["schemas"]["InspectionSignoffView"][];
            summary: components["schemas"]["InspectionSummary"];
        };
        InspectionItemView: {
            baseline: components["schemas"]["InspectionBaselineView"] | null;
            category: components["schemas"]["ItemCategory"];
            condition: components["schemas"]["ItemCondition"];
            /** Format: uuid */
            id: string;
            name: string;
            note: string | null;
            photos: components["schemas"]["InspectionPhotoView"][];
            /** Format: int32 */
            quantity: number;
            reviews: components["schemas"]["InspectionReviewView"][];
            /** Format: date-time */
            updatedAt: string | null;
            updatedByName: string | null;
        };
        InspectionPhotoView: {
            canDelete: boolean;
            /** Format: int32 */
            height: number | null;
            /** Format: uuid */
            id: string;
            purpose: components["schemas"]["PhotoPurpose"];
            /** Format: date-time */
            receivedAt: string;
            sha256: string;
            /** Format: int64 */
            sizeBytes: number;
            uploadedByName: string;
            url: string;
            /** Format: int32 */
            width: number | null;
        };
        InspectionReviewRequest: {
            comment?: string | null;
            decision: components["schemas"]["ReviewDecision"];
        };
        InspectionReviewState: {
            awaitingSignatureFrom: string[];
            canFinalize: boolean;
            canReopen: boolean;
            /** Format: int32 */
            disputedItems: number;
            iAmReviewer: boolean;
            iHaveSigned: boolean;
            /** Format: int32 */
            itemsAwaitingMyReview: number;
        };
        InspectionReviewView: {
            comment: string | null;
            /** Format: date-time */
            decidedAt: string;
            decision: components["schemas"]["ReviewDecision"];
            mine: boolean;
            reviewerName: string;
        };
        InspectionRoomGroup: {
            /** Format: int32 */
            checkedItems: number;
            items: components["schemas"]["InspectionItemView"][];
            name: string;
            roomType: components["schemas"]["RoomType"];
        };
        InspectionSignoffView: {
            /** Format: date-time */
            at: string;
            name: string;
            outcome: components["schemas"]["SignoffOutcome"];
            role: components["schemas"]["TenancyRole"];
            /** Format: uuid */
            userId: string;
        };
        InspectionStartRequest: {
            type: components["schemas"]["InspectionType"];
        };
        /** @enum {string} */
        InspectionStatus: "IN_PROGRESS" | "COMPLETED" | "LOCKED";
        InspectionSummary: {
            /** Format: int32 */
            checkedItems: number;
            /** Format: date-time */
            completedAt: string | null;
            completedByName: string | null;
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            lockedAt: string | null;
            /** Format: int32 */
            photoCount: number;
            recordHash: string | null;
            /** Format: date-time */
            reviewDeadline: string | null;
            /** Format: date-time */
            startedAt: string;
            startedByName: string;
            status: components["schemas"]["InspectionStatus"];
            /** Format: int32 */
            totalItems: number;
            type: components["schemas"]["InspectionType"];
        };
        /** @enum {string} */
        InspectionType: "MOVE_IN" | "MOVE_OUT";
        InspectionUpdateItemRequest: {
            condition: components["schemas"]["ItemCondition"];
            note?: string | null;
        };
        InspectionVerificationView: {
            /** Format: date-time */
            checkedAt: string;
            intact: boolean;
            /** Format: int32 */
            photosChecked: number;
            /** Format: int32 */
            photosMismatched: number;
            recomputedFingerprint: string;
            recordMatches: boolean;
            storedFingerprint: string;
        };
        /** @enum {string} */
        ItemCategory: "WALLS" | "FLOOR" | "CEILING" | "DOOR" | "WINDOW" | "ELECTRICAL" | "PLUMBING" | "FIXTURE" | "FURNITURE" | "APPLIANCE" | "METER" | "KEYS" | "OTHER";
        /** @enum {string} */
        ItemChange: "SAME" | "WORSE" | "BETTER" | "CHANGED" | "NEW" | "PENDING";
        /** @enum {string} */
        ItemCondition: "NOT_CHECKED" | "GOOD" | "WORN" | "DAMAGED" | "NOT_WORKING" | "MISSING" | "NOT_APPLICABLE";
        MeAcceptTermsRequest: {
            version: string;
        };
        MetaResponse: {
            environment: string;
            name: string;
            version: string;
        };
        MeUpdateProfileRequest: {
            displayName: string;
        };
        MoveOutInspectionRef: {
            /** Format: uuid */
            id: string;
            status: components["schemas"]["InspectionStatus"];
        };
        MoveOutNoticeRequest: {
            /** Format: date */
            moveOutDate: string;
            note?: string | null;
        };
        MoveOutNoticeView: {
            canWithdraw: boolean;
            /** Format: date-time */
            givenAt: string;
            givenByName: string;
            givenByRole: components["schemas"]["TenancyRole"] | null;
            /** Format: uuid */
            id: string;
            /** Format: date */
            moveOutDate: string;
            note: string | null;
        };
        MoveOutOverview: {
            active: boolean;
            /** Format: date */
            agreedEndDate: string | null;
            canGiveNotice: boolean;
            canStartInspection: boolean;
            /** Format: date */
            earliestMoveOutDate: string;
            inspectionBlockedReason: string | null;
            /** Format: date */
            inspectionOpensOn: string | null;
            /** Format: date */
            lastDay: string | null;
            moveIn: components["schemas"]["MoveOutInspectionRef"] | null;
            moveOut: components["schemas"]["MoveOutInspectionRef"] | null;
            notice: components["schemas"]["MoveOutNoticeView"] | null;
            /** Format: int32 */
            noticePeriodDays: number;
        };
        NotificationPage: {
            more: boolean;
            notifications: components["schemas"]["NotificationView"][];
            /** Format: int64 */
            unread: number;
        };
        NotificationPreference: {
            category: components["schemas"]["Category"];
            email: boolean;
            label: string;
            optional: boolean;
        };
        NotificationPreferenceUpdate: {
            category: components["schemas"]["Category"];
            email: boolean;
        };
        NotificationUnreadCount: {
            /** Format: int64 */
            unread: number;
        };
        NotificationView: {
            body: string;
            category: components["schemas"]["Category"];
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            link: string | null;
            read: boolean;
            /** Format: uuid */
            tenancyId: string | null;
            title: string;
        };
        /** @enum {string} */
        PaymentMethod: "ONLINE" | "UPI" | "BANK_TRANSFER" | "CASH" | "CHEQUE" | "OTHER";
        /** @enum {string} */
        PaymentStatus: "CREATED" | "CAPTURED" | "FAILED" | "PENDING_CONFIRMATION" | "CONFIRMED" | "REJECTED" | "VOIDED";
        /** @enum {string} */
        PhotoPurpose: "RECORD" | "DISPUTE";
        PrivacyDeleteRequest: {
            code: string;
        };
        /** @description An error, as RFC 9457 problem details */
        Problem: {
            /** @description What happened and what to do, safe to show to people */
            detail?: string;
            /** @description Invalid fields and why, for validation errors */
            errors?: {
                [key: string]: string;
            };
            /** @description The request path */
            instance?: string;
            /** @description Quote this when reporting a problem */
            requestId?: string;
            /** Format: int32 */
            status: number;
            /** @description Short summary, e.g. "Tenancy in progress" */
            title: string;
            /** @description Problem type URI; `about:blank` for most */
            type?: string;
        } & {
            [key: string]: unknown;
        };
        /** @enum {string} */
        PropertyType: "APARTMENT" | "INDEPENDENT_HOUSE" | "BUILDER_FLOOR" | "PG_ROOM" | "OTHER";
        /** @enum {string} */
        RefundStatus: "SENT" | "CONFIRMED" | "NOT_RECEIVED";
        /** @enum {string} */
        RentChargeStatus: "PAID" | "PARTLY_PAID" | "OVERDUE" | "DUE_TODAY" | "UPCOMING";
        RentChargeView: {
            /** Format: int64 */
            amountPaise: number;
            /** Format: date */
            dueDate: string;
            /** Format: uuid */
            id: string;
            kind: components["schemas"]["ChargeKind"];
            label: string;
            /** Format: int64 */
            paidPaise: number;
            period: string | null;
            /** Format: int64 */
            remainingPaise: number;
            status: components["schemas"]["RentChargeStatus"];
        };
        RentCheckoutResult: {
            gatewayOrderId: string;
            gatewayPaymentId: string;
            signature: string;
        };
        RentCheckoutView: {
            /** Format: int64 */
            amountPaise: number;
            currency: string;
            description: string;
            gateway: components["schemas"]["GatewayMode"];
            keyId: string | null;
            orderId: string;
            payerEmail: string;
            payerName: string;
            /** Format: uuid */
            paymentId: string;
        };
        RentDecisionRequest: {
            reason?: string | null;
        };
        RentLedgerCheck: {
            balanced: boolean;
            balances: {
                /** Format: int64 */
                DEDUCTIONS?: number;
                /** Format: int64 */
                DEPOSIT_LIABILITY?: number;
                /** Format: int64 */
                GATEWAY_CLEARING?: number;
                /** Format: int64 */
                LANDLORD_DIRECT?: number;
                /** Format: int64 */
                RENT_INCOME?: number;
                /** Format: int64 */
                TENANT_RECEIVABLE?: number;
            };
            /** Format: int64 */
            entries: number;
            /** Format: int64 */
            totalCreditsPaise: number;
            /** Format: int64 */
            totalDebitsPaise: number;
        };
        RentOfflinePaymentRequest: {
            /** Format: int64 */
            amountPaise: number;
            method: components["schemas"]["PaymentMethod"];
            note?: string | null;
            /** Format: date */
            paidOn: string;
            /** Format: uuid */
            payerId?: string | null;
            reference?: string | null;
        };
        RentOrderRequest: {
            /** Format: int64 */
            amountPaise: number;
        };
        RentOverview: {
            active: boolean;
            charges: components["schemas"]["RentChargeView"][];
            ended: boolean;
            /** Format: date */
            endsOn: string | null;
            gateway: components["schemas"]["GatewayMode"];
            ledger: components["schemas"]["RentLedgerCheck"];
            nextDue: components["schemas"]["RentChargeView"] | null;
            payments: components["schemas"]["RentPaymentView"][];
            permissions: components["schemas"]["RentPermissions"];
            statement: components["schemas"]["RentStatementRowView"][];
            tenants: components["schemas"]["RentParty"][];
            totals: components["schemas"]["RentTotals"];
        };
        RentParty: {
            name: string;
            /** Format: uuid */
            userId: string;
        };
        RentPaymentView: {
            /** Format: int64 */
            amountPaise: number;
            canConfirm: boolean;
            canVoid: boolean;
            /** Format: date-time */
            createdAt: string;
            decisionReason: string | null;
            failureReason: string | null;
            gatewayPaymentId: string | null;
            /** Format: uuid */
            id: string;
            method: components["schemas"]["PaymentMethod"];
            note: string | null;
            /** Format: date */
            paidOn: string | null;
            /** Format: uuid */
            payerId: string;
            payerName: string;
            receiptNumber: string | null;
            recordedByName: string;
            reference: string | null;
            /** Format: date-time */
            settledAt: string | null;
            status: components["schemas"]["PaymentStatus"];
        };
        RentPermissions: {
            canPayOnline: boolean;
            canRecordPayment: boolean;
            isLandlord: boolean;
        };
        RentSimulatedCheckout: {
            error: string | null;
            gatewayOrderId: string;
            gatewayPaymentId: string;
            signature: string | null;
            succeeded: boolean;
        };
        RentSimulateRequest: {
            succeed: boolean;
        };
        RentStatementRowView: {
            /** Format: int64 */
            balancePaise: number;
            /** Format: int64 */
            chargedPaise: number;
            /** Format: date */
            date: string;
            description: string;
            kind: components["schemas"]["EntryKind"];
            /** Format: int64 */
            paidPaise: number;
        };
        RentTotals: {
            /** Format: int64 */
            advancePaise: number;
            /** Format: int64 */
            depositHeldPaise: number;
            /** Format: int64 */
            depositPaise: number;
            /** Format: int64 */
            dueNowPaise: number;
            /** Format: int64 */
            monthlyRentPaise: number;
            /** Format: int64 */
            paidToDatePaise: number;
            /** Format: int64 */
            payablePaise: number;
        };
        RepairActions: {
            acknowledge: boolean;
            cancel: boolean;
            close: boolean;
            comment: boolean;
            reopen: boolean;
            resolve: boolean;
            start: boolean;
        };
        /** @enum {string} */
        RepairCategory: "PLUMBING" | "ELECTRICAL" | "APPLIANCE" | "FURNITURE" | "STRUCTURE" | "PEST" | "OTHER";
        /** @enum {string} */
        RepairEventKind: "RAISED" | "COMMENT" | "PHOTO" | "ACKNOWLEDGED" | "STARTED" | "RESOLVED" | "REOPENED" | "CLOSED" | "AUTO_CLOSED" | "CANCELLED";
        RepairEventView: {
            actorName: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            kind: components["schemas"]["RepairEventKind"];
            message: string | null;
            photos: components["schemas"]["RepairPhotoView"][];
        };
        RepairMessageRequest: {
            message?: string | null;
        };
        RepairPhotoView: {
            /** Format: uuid */
            id: string;
            /** Format: date-time */
            receivedAt: string;
            sha256: string;
            uploadedByName: string;
            url: string;
        };
        RepairRaiseRequest: {
            category: components["schemas"]["RepairCategory"];
            description: string;
            roomName?: string | null;
            title: string;
            urgency: components["schemas"]["RepairUrgency"];
        };
        RepairResolveRequest: {
            costBorneBy?: components["schemas"]["CostBorneBy"] | null;
            /** Format: int64 */
            costPaise?: number | null;
            message?: string | null;
        };
        /** @enum {string} */
        RepairStatus: "OPEN" | "ACKNOWLEDGED" | "IN_PROGRESS" | "RESOLVED" | "CLOSED" | "CANCELLED";
        RepairTicketDetail: {
            /** Format: date-time */
            acknowledgedAt: string | null;
            actions: components["schemas"]["RepairActions"];
            /** Format: date-time */
            closedAt: string | null;
            costBorneBy: components["schemas"]["CostBorneBy"] | null;
            /** Format: int64 */
            costPaise: number | null;
            description: string;
            events: components["schemas"]["RepairEventView"][];
            /** Format: date-time */
            resolvedAt: string | null;
            summary: components["schemas"]["RepairTicketSummary"];
        };
        RepairTicketList: {
            /** Format: int32 */
            awaitingConfirmation: number;
            canRaise: boolean;
            /** Format: int32 */
            open: number;
            /** Format: int32 */
            overdue: number;
            rooms: string[];
            tickets: components["schemas"]["RepairTicketSummary"][];
        };
        RepairTicketSummary: {
            category: components["schemas"]["RepairCategory"];
            /** Format: int32 */
            comments: number;
            /** Format: uuid */
            id: string;
            /** Format: int32 */
            number: number;
            overdue: boolean;
            /** Format: int32 */
            photos: number;
            /** Format: date-time */
            raisedAt: string;
            raisedByName: string;
            /** Format: date-time */
            responseDueAt: string;
            roomName: string | null;
            status: components["schemas"]["RepairStatus"];
            title: string;
            /** Format: date-time */
            updatedAt: string;
            urgency: components["schemas"]["RepairUrgency"];
        };
        /** @enum {string} */
        RepairUrgency: "URGENT" | "NORMAL" | "LOW";
        /** @enum {string} */
        ReviewDecision: "ACCEPTED" | "DISPUTED";
        /** @enum {string} */
        RoomTemplatesLayout: "RK_1" | "BHK_1" | "BHK_2" | "BHK_3" | "BHK_4" | "EMPTY";
        /** @enum {string} */
        RoomType: "GENERAL" | "LIVING" | "BEDROOM" | "KITCHEN" | "BATHROOM" | "BALCONY" | "DINING" | "STUDY" | "UTILITY" | "OTHER";
        SettlementActions: {
            addClaims: boolean;
            confirmRefund: boolean;
            finalizeAfterDeadline: boolean;
            propose: boolean;
            recordRefund: boolean;
            reportNotReceived: boolean;
            start: boolean;
        };
        /** @enum {string} */
        SettlementAgreementBasis: "ALL_ACCEPTED" | "DEADLINE_PASSED";
        SettlementClaimActions: {
            edit: boolean;
            respond: boolean;
            revise: boolean;
            withdraw: boolean;
        };
        SettlementClaimRequest: {
            /** Format: int64 */
            amountPaise: number;
            description: string;
            /** Format: uuid */
            inspectionItemId?: string | null;
            kind: components["schemas"]["ClaimKind"];
            /** Format: uuid */
            repairTicketId?: string | null;
        };
        SettlementClaimView: {
            actions: components["schemas"]["SettlementClaimActions"];
            /** Format: int64 */
            amountPaise: number;
            /** Format: int64 */
            counterPaise: number | null;
            description: string;
            /** Format: uuid */
            id: string;
            item: components["schemas"]["SettlementItemEvidence"] | null;
            kind: components["schemas"]["ClaimKind"];
            /** Format: int64 */
            originalPaise: number;
            /** Format: int32 */
            position: number;
            repair: components["schemas"]["SettlementRepairEvidence"] | null;
            /** Format: date-time */
            respondedAt: string | null;
            respondedByName: string | null;
            responseReason: string | null;
            status: components["schemas"]["ClaimStatus"];
        };
        /** @enum {string} */
        SettlementDecision: "ACCEPT" | "DISPUTE";
        /** @enum {string} */
        SettlementEventKind: "STARTED" | "PROPOSED" | "CLAIM_ACCEPTED" | "CLAIM_DISPUTED" | "CLAIM_REVISED" | "CLAIM_WITHDRAWN" | "AGREED" | "REFUND_SENT" | "REFUND_CONFIRMED" | "REFUND_NOT_RECEIVED" | "SETTLED";
        SettlementEventView: {
            actorName: string;
            /** Format: date-time */
            createdAt: string;
            kind: components["schemas"]["SettlementEventKind"];
            message: string | null;
        };
        SettlementItemEvidence: {
            after: components["schemas"]["ItemCondition"];
            afterNote: string;
            afterPhotos: components["schemas"]["SettlementPhotoRef"][];
            before: components["schemas"]["ItemCondition"];
            beforeNote: string | null;
            beforePhotos: components["schemas"]["SettlementPhotoRef"][];
            change: components["schemas"]["ItemChange"];
            /** Format: uuid */
            itemId: string;
            name: string;
            roomName: string;
        };
        SettlementNoteRequest: {
            note?: string | null;
        };
        SettlementPhotoRef: {
            /** Format: uuid */
            id: string;
            url: string;
        };
        SettlementRefundRequest: {
            method: components["schemas"]["PaymentMethod"];
            /** Format: date */
            paidOn: string;
            reference?: string | null;
        };
        SettlementRefundView: {
            /** Format: int64 */
            amountPaise: number;
            decisionReason: string | null;
            /** Format: uuid */
            id: string;
            method: components["schemas"]["PaymentMethod"];
            /** Format: date */
            paidOn: string;
            /** Format: date-time */
            recordedAt: string;
            reference: string;
            status: components["schemas"]["RefundStatus"];
        };
        SettlementRepairEvidence: {
            costBorneBy: components["schemas"]["CostBorneBy"] | null;
            /** Format: int64 */
            costPaise: number | null;
            /** Format: int32 */
            number: number;
            status: components["schemas"]["RepairStatus"];
            /** Format: uuid */
            ticketId: string;
            title: string;
        };
        SettlementRepairOption: {
            costBorneBy: components["schemas"]["CostBorneBy"];
            /** Format: int64 */
            costPaise: number;
            /** Format: int32 */
            number: number;
            /** Format: uuid */
            ticketId: string;
            title: string;
        };
        SettlementRespondRequest: {
            /** Format: int64 */
            counterPaise?: number | null;
            decision: components["schemas"]["SettlementDecision"];
            reason?: string | null;
        };
        SettlementReviseRequest: {
            /** Format: int64 */
            amountPaise: number;
            note?: string | null;
        };
        /** @enum {string} */
        SettlementStatus: "DRAFT" | "PROPOSED" | "AGREED" | "REFUND_SENT" | "SETTLED";
        SettlementSuggestion: {
            after: components["schemas"]["ItemCondition"];
            before: components["schemas"]["ItemCondition"];
            /** Format: uuid */
            itemId: string;
            name: string;
            roomName: string;
        };
        SettlementTotals: {
            /** Format: int64 */
            deductionsPaise: number;
            /** Format: int64 */
            depositPaidPaise: number;
            /** Format: int64 */
            depositPaise: number;
            frozen: boolean;
            /** Format: int64 */
            netPaise: number;
            /** Format: int64 */
            owedPaise: number;
        };
        SettlementView: {
            actions: components["schemas"]["SettlementActions"];
            /** Format: date-time */
            agreedAt: string | null;
            agreementBasis: components["schemas"]["SettlementAgreementBasis"] | null;
            blockedReason: string | null;
            claims: components["schemas"]["SettlementClaimView"][];
            /** Format: date-time */
            createdAt: string | null;
            deadlinePassed: boolean;
            events: components["schemas"]["SettlementEventView"][];
            exists: boolean;
            isLandlord: boolean;
            /** Format: date-time */
            proposedAt: string | null;
            recordHash: string | null;
            refund: components["schemas"]["SettlementRefundView"] | null;
            repairs: components["schemas"]["SettlementRepairOption"][];
            /** Format: date-time */
            responseDueAt: string | null;
            status: components["schemas"]["SettlementStatus"] | null;
            suggestions: components["schemas"]["SettlementSuggestion"][];
            totals: components["schemas"]["SettlementTotals"];
        };
        /** @enum {string} */
        SignoffOutcome: "SIGNED" | "NO_RESPONSE";
        TenancyAcceptedInvite: {
            /** Format: uuid */
            tenancyId: string;
        };
        TenancyActivityView: {
            action: string;
            actorName: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: uuid */
            id: string;
            summary: string;
        };
        TenancyCreatedInvite: {
            email: string | null;
            emailed: boolean;
            /** Format: date-time */
            expiresAt: string;
            /** Format: uuid */
            id: string;
            role: components["schemas"]["TenancyRole"];
            token: string;
        };
        TenancyDetail: {
            /** Format: date-time */
            activatedAt: string | null;
            /** Format: date-time */
            createdAt: string;
            editable: boolean;
            /** Format: uuid */
            id: string;
            iHaveConfirmed: boolean;
            members: components["schemas"]["TenancyMemberView"][];
            myRole: components["schemas"]["TenancyRole"];
            pendingInvites: components["schemas"]["TenancyInviteView"][];
            property: components["schemas"]["TenancyPropertyView"];
            rooms: components["schemas"]["TenancyRoomView"][];
            status: components["schemas"]["TenancyStatus"];
            terms: components["schemas"]["TenancyTermsView"];
            /** Format: int32 */
            termsVersion: number;
        };
        TenancyInvitePreview: {
            city: string;
            /** Format: date-time */
            expiresAt: string;
            invitedBy: string;
            /** Format: int64 */
            monthlyRentPaise: number;
            propertyNickname: string;
            restrictedToEmail: boolean;
            role: components["schemas"]["TenancyRole"];
            /** Format: int64 */
            securityDepositPaise: number;
            /** Format: date */
            startDate: string;
        };
        TenancyInviteView: {
            /** Format: date-time */
            createdAt: string;
            email: string | null;
            /** Format: date-time */
            expiresAt: string;
            /** Format: uuid */
            id: string;
            role: components["schemas"]["TenancyRole"];
        };
        TenancyItemView: {
            category: components["schemas"]["ItemCategory"];
            /** Format: uuid */
            id: string;
            name: string;
            /** Format: int32 */
            quantity: number;
        };
        TenancyMemberView: {
            /** Format: date-time */
            confirmedAt: string | null;
            confirmedCurrentVersion: boolean;
            displayName: string;
            email: string | null;
            isMe: boolean;
            role: components["schemas"]["TenancyRole"];
            /** Format: uuid */
            userId: string;
        };
        TenancyPropertyView: {
            addressLine1: string;
            addressLine2: string | null;
            city: string;
            /** Format: uuid */
            id: string;
            locality: string | null;
            nickname: string;
            pincode: string;
            propertyType: components["schemas"]["PropertyType"];
            state: string;
        };
        TenancyRequestsConfirmRequest: {
            /** Format: int32 */
            termsVersion: number;
        };
        TenancyRequestsCreateTenancyRequest: {
            layout: components["schemas"]["RoomTemplatesLayout"];
            myRole: components["schemas"]["TenancyRole"];
            property: components["schemas"]["TenancyRequestsPropertyRequest"];
            terms: components["schemas"]["TenancyRequestsTermsRequest"];
        };
        TenancyRequestsInviteRequest: {
            /** Format: email */
            email?: string | null;
            role: components["schemas"]["TenancyRole"];
        };
        TenancyRequestsItemRequest: {
            category: components["schemas"]["ItemCategory"];
            name: string;
            /** Format: int32 */
            quantity: number;
        };
        TenancyRequestsPropertyRequest: {
            addressLine1: string;
            addressLine2?: string | null;
            city: string;
            locality?: string | null;
            nickname: string;
            pincode: string;
            propertyType: components["schemas"]["PropertyType"];
            state: string;
        };
        TenancyRequestsRenameRoomRequest: {
            name: string;
        };
        TenancyRequestsRoomRequest: {
            name: string;
            roomType: components["schemas"]["RoomType"];
            withDefaultItems: boolean;
        };
        TenancyRequestsTermsRequest: {
            /** Format: date */
            endDate?: string | null;
            endDateAfterStart?: boolean;
            /** Format: int64 */
            monthlyRentPaise: number;
            /** Format: int32 */
            noticePeriodDays: number;
            /** Format: int32 */
            rentDueDay: number;
            /** Format: int64 */
            securityDepositPaise: number;
            /** Format: date */
            startDate: string;
        };
        /** @enum {string} */
        TenancyRole: "LANDLORD" | "TENANT";
        TenancyRoomView: {
            /** Format: uuid */
            id: string;
            items: components["schemas"]["TenancyItemView"][];
            name: string;
            roomType: components["schemas"]["RoomType"];
        };
        /** @enum {string} */
        TenancyStatus: "DRAFT" | "PENDING_CONFIRMATION" | "ACTIVE" | "CANCELLED" | "ENDED";
        TenancySummary: {
            city: string;
            /** Format: uuid */
            id: string;
            /** Format: int64 */
            monthlyRentPaise: number;
            myRole: components["schemas"]["TenancyRole"];
            needsMyConfirmation: boolean;
            otherMembers: string[];
            propertyNickname: string;
            /** Format: date */
            startDate: string;
            status: components["schemas"]["TenancyStatus"];
        };
        TenancyTermsView: {
            /** Format: date */
            endDate: string | null;
            /** Format: int64 */
            monthlyRentPaise: number;
            /** Format: int32 */
            noticePeriodDays: number;
            /** Format: int32 */
            rentDueDay: number;
            /** Format: int64 */
            securityDepositPaise: number;
            /** Format: date */
            startDate: string;
        };
        /** @enum {string} */
        TermKey: "MONTHLY_RENT" | "SECURITY_DEPOSIT" | "MAINTENANCE" | "RENT_DUE_DAY" | "START_DATE" | "DURATION" | "LOCK_IN" | "NOTICE_PERIOD" | "RENT_ESCALATION" | "DEPOSIT_REFUND" | "UTILITIES" | "LATE_PAYMENT";
        /** @enum {string} */
        TermKeyUnit: "PAISE" | "DAY_OF_MONTH" | "DATE" | "MONTHS" | "DAYS" | "BASIS_POINTS" | "TEXT";
        UserResponse: {
            admin: boolean;
            /** Format: date-time */
            createdAt: string;
            currentTermsVersion: string;
            demo: components["schemas"]["UserResponseDemo"] | null;
            displayName: string | null;
            email: string;
            /** Format: uuid */
            id: string;
            termsAccepted: boolean;
            /** Format: date-time */
            termsAcceptedAt: string | null;
            termsVersion: string | null;
        };
        UserResponseDemo: {
            /** Format: date-time */
            expiresAt: string;
            otherName: string;
            /** @enum {string} */
            role: "TENANT" | "LANDLORD";
        };
        VerifyVerifiedDocument: {
            city: string;
            code: string;
            /** Format: date-time */
            issuedAt: string;
            kind: string;
            /** Format: int32 */
            pages: number;
            sha256: string;
            /** Format: int64 */
            sizeBytes: number;
            title: string;
        };
        /** @enum {string} */
        WatchOutCode: "NON_REFUNDABLE_DEPOSIT" | "LOCK_IN_PENALTY" | "MOVE_OUT_CHARGES" | "ENTRY_WITHOUT_NOTICE" | "ONE_SIDED_TERMINATION" | "HIGH_ESCALATION" | "LATE_FEE" | "HIGH_DEPOSIT" | "OTHER";
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
};
export type $defs = Record<string, never>;
export interface operations {
    adminActions: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminActionRow"][];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    adminOverview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    adminSystem: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminSystemStatus"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    adminUsers: {
        parameters: {
            query?: {
                page?: number;
                query?: string;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminUserPage"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    adminRestore: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                userId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminUserRow"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    adminSuspend: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                userId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AdminSuspendRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AdminUserRow"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    authLogout: {
        parameters: {
            query?: never;
            header?: {
                "X-Rentora-Client"?: string;
            };
            path?: never;
            cookie?: {
                rentora_refresh?: string;
            };
        };
        requestBody?: never;
        responses: {
            /** @description Signed out; the refresh-token cookie is cleared */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    authRequestCode: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AuthCodeRequest"];
            };
        };
        responses: {
            /** @description Accepted, whether or not the email has an account */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuthCodeRequestedResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    authVerifyCode: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AuthVerifyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuthSessionResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    authRefresh: {
        parameters: {
            query?: never;
            header?: {
                "X-Rentora-Client"?: string;
            };
            path?: never;
            cookie?: {
                rentora_refresh?: string;
            };
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuthSessionResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    demoInfo: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DemoInfo"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    demoStart: {
        parameters: {
            query?: never;
            header?: {
                "X-Rentora-Client"?: string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DemoStartRequest"];
            };
        };
        responses: {
            /** @description Signed in to a new demo sandbox; the refresh-token cookie is set */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuthSessionResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    demoEnd: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Deleted; the refresh-token cookie is cleared */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    demoSwitchSides: {
        parameters: {
            query?: never;
            header?: {
                "X-Rentora-Client"?: string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AuthSessionResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    invitePreview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                token: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyInvitePreview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inviteAccept: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                token: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyAcceptedInvite"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    meMe: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    meUpdate: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MeUpdateProfileRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    privacyDeletionPreview: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AccountDeletionPreview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    privacyDelete: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PrivacyDeleteRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    privacyRequestDeletion: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Accepted */
            202: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    privacyDownload: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description data.json, README.txt and your photos */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/zip": string;
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    notificationPreferences: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationPreference"][];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    notificationUpdate: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["NotificationPreferenceUpdate"][];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationPreference"][];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    meAcceptTerms: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MeAcceptTermsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    metaMeta: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MetaResponse"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    notificationList: {
        parameters: {
            query?: {
                before?: string;
                unreadOnly?: boolean;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationPage"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    notificationRead: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationUnreadCount"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    notificationReadAll: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationUnreadCount"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    notificationUnread: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationUnreadCount"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    simulatorPay: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                orderId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RentSimulateRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentSimulatedCheckout"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    photoPhoto: {
        parameters: {
            query: {
                expires: number;
                signature: string;
            };
            header?: never;
            path: {
                photoId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description The photo as stored */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "image/jpeg": string;
                    "image/png": string;
                    "image/webp": string;
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyList: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancySummary"][];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyCreate: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsCreateTenancyRequest"];
            };
        };
        responses: {
            /** @description Created; Location points at the tenancy */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyGet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyActivity: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyActivityView"][];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyCancel: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyConfirm: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsConfirmRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyUpdateProperty: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsPropertyRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    tenancyUpdateTerms: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsTermsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementView: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AgreementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementUpload: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    file: string;
                };
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AgreementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementDelete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AgreementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementAnalyze: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AgreementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementFile: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/pdf": string;
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementAsk: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AgreementQuestionRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AgreementQuestionView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    agreementPaste: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["AgreementTextRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AgreementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionList: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionSummary"][];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionStart: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InspectionStartRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionGet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionAmend: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InspectionAmendRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionComplete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionFinalizeReview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionAddItem: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InspectionAddItemRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionUpdateItem: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                itemId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InspectionUpdateItemRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionItemView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionUploadPhoto: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                itemId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    file: string;
                };
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionPhotoView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionDeletePhoto: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                itemId: string;
                photoId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionReview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                itemId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["InspectionReviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionReopen: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionReport: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/pdf": string;
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionAcceptRemaining: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionSign: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inspectionVerify: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inspectionId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InspectionVerificationView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inviteCreate: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsInviteRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyCreatedInvite"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    inviteRevoke: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                inviteId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    moveOutOverview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MoveOutOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    moveOutGiveNotice: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MoveOutNoticeRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MoveOutOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    moveOutWithdraw: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MoveOutOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentOverview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentCreateOrder: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RentOrderRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentCheckoutView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentRecordOffline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RentOfflinePaymentRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentCompleteCheckout: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RentCheckoutResult"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentConfirm: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentReceipt: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/pdf": string;
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentReject: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RentDecisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    rentVoidPayment: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                paymentId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RentDecisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RentOverview"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairList: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketList"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairRaise: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairRaiseRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairGet: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairAcknowledge: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairMessageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairCancel: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairMessageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairClose: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairMessageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairComment: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairMessageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairPhoto: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody?: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    file: string;
                };
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairReopen: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairMessageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairResolve: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairResolveRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    repairStart: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
                ticketId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RepairMessageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RepairTicketDetail"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    roomAddRoom: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsRoomRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyRoomView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    roomDeleteRoom: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                roomId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    roomRenameRoom: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                roomId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsRenameRoomRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyRoomView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    roomAddItem: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                roomId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsItemRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyRoomView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    roomUpdateItem: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                itemId: string;
                roomId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TenancyRequestsItemRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyRoomView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    roomDeleteItem: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                itemId: string;
                roomId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TenancyRoomView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementView: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementStart: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementAddClaim: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementClaimRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementEditClaim: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                claimId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementClaimRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementDeleteClaim: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                claimId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementRespond: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                claimId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementRespondRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementRevise: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                claimId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementReviseRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementWithdraw: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                claimId: string;
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementNoteRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementFinalizeAfterDeadline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementPropose: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementRecordRefund: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementRefundRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementConfirmRefund: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementRefundNotReceived: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SettlementNoteRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SettlementView"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    settlementStatement: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                tenancyId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/pdf": string;
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    verifyVerify: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                code: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["VerifyVerifiedDocument"];
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
    gatewayWebhookRazorpay: {
        parameters: {
            query?: never;
            header?: {
                "X-Razorpay-Event-Id"?: string;
                "X-Razorpay-Signature"?: string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "*/*": string;
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": {
                        [key: string]: string;
                    };
                };
            };
            /** @description Error (problem details) */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/problem+json": components["schemas"]["Problem"];
                };
            };
        };
    };
}
