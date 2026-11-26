import IdentityLookup
import Foundation

/// Embedded SMS filter. Evaluation is 100% on-device and fails open on error.
final class MessageFilterExtension: ILMessageFilterExtension, ILMessageFilterQueryHandling {

    func handle(
        _ queryRequest: ILMessageFilterQueryRequest,
        context: ILMessageFilterExtensionContext,
        completion: @escaping (ILMessageFilterQueryResponse) -> Void
    ) {
        let response = ILMessageFilterQueryResponse()
        let sender = queryRequest.sender ?? ""
        let body = queryRequest.messageBody ?? ""

        do {
            let verdict = try evaluateSms(
                configPath: ConfigStore.configPath,
                sender: sender,
                body: body
            )
            switch verdict {
            case .junk:
                response.action = .junk
            default:
                response.action = .allow
            }
        } catch {
            // Fail open, even if the rules file is missing or malformed.
            response.action = .allow
        }

        completion(response)
    }
}
